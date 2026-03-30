package com.chatdan.flowvisualizer;

import com.fasterxml.jackson.databind.JsonNode;
import com.intellij.openapi.project.Project;
import com.intellij.psi.*;
import com.intellij.psi.util.PsiTreeUtil;
import java.util.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.*;

public class FlowAnalyzer {

    private final Map<String, List<PsiClass>> components;
    private final Map<String, String> classToTypeMap = new HashMap<>();
    private final Map<String, List<PsiMethod>> eventListeners = new HashMap<>();

    public FlowAnalyzer(Map<String, List<PsiClass>> components) {
        this.components = components;
        
        // Populate map for fast lookup
        components.forEach((type, classes) -> {
            String singularType = type.endsWith("s") ? type.substring(0, type.length() - 1) : type;
            // Handle special singulars
            if ("Advice".equals(type)) singularType = "ExceptionHandler";

            for (PsiClass cls : classes) {
                String qName = cls.getQualifiedName();
                if (qName != null) {
                    classToTypeMap.put(qName, singularType);

                    // Also map implemented interfaces
                    for (PsiClass inter : cls.getInterfaces()) {
                        String interName = inter.getQualifiedName();
                        if (interName != null) {
                            classToTypeMap.putIfAbsent(interName, singularType);
                        }
                    }

                    // Index Event Listeners
                    for (PsiMethod method : cls.getMethods()) {
                        if (method.hasAnnotation("org.springframework.context.event.EventListener")) {
                            PsiParameter[] params = method.getParameterList().getParameters();
                            if (params.length > 0) {
                                String eventType = params[0].getType().getCanonicalText();
                                eventListeners.computeIfAbsent(eventType, k -> new ArrayList<>()).add(method);
                            }
                        }
                    }
                }
            }
        });
    }
    public String analyzeFlowAsJson(Project project) {
        ObjectMapper mapper = new ObjectMapper();
        ObjectNode root = mapper.createObjectNode();

        // --- Global filters/interceptors ---
        ArrayNode globals = root.putArray("globals");
        for (PsiClass f : components.getOrDefault("Filters", Collections.emptyList())) {
            ObjectNode node = globals.addObject();
            node.put("type", "Filter");
            node.put("name", f.getName());
        }
        for (PsiClass i : components.getOrDefault("Interceptors", Collections.emptyList())) {
            ObjectNode node = globals.addObject();
            node.put("type", "Interceptor");
            node.put("name", i.getName());
        }

        // --- Controllers ---
        ArrayNode controllers = root.putArray("controllers");
        int aspectCount = components.getOrDefault("Aspects", Collections.emptyList()).size();

        for (PsiClass controller : components.getOrDefault("Controllers", Collections.emptyList())) {
            ObjectNode ctrl = controllers.addObject();
            ctrl.put("name", controller.getName());
            ctrl.put("aspectCount", aspectCount);
            ArrayNode endpoints = ctrl.putArray("endpoints");

            for (PsiMethod method : controller.getMethods()) {
                if (!isEndpoint(method)) continue;

                List<String> steps = new ArrayList<>();
                traceMethod(method, steps, new HashSet<>());

                ObjectNode ep = endpoints.addObject();
                ep.put("name", method.getName());
                ep.put("httpMethod", inferHttpMethod(method));
                ep.put("fileUpload", hasParameterType(method, "org.springframework.web.multipart.MultipartFile"));
                ep.put("validated", hasAnnotationOnParams(method, "javax.validation.Valid")
                        || hasAnnotationOnParams(method, "jakarta.validation.Valid"));

                // Raw steps
                ArrayNode flow = ep.putArray("flow");
                for (String s : steps) flow.add(s);

                // Visual nodes — start with Controller node, then traced steps, then DB if needed
                ArrayNode visualNodes = ep.putArray("visualNodes");
                ObjectNode ctrlNode = mapper.createObjectNode();
                ctrlNode.put("type", "controller");
                ctrlNode.put("label", controller.getName());
                visualNodes.add(ctrlNode);

                for (JsonNode n : buildFlowNodes(steps, mapper)) {
                    visualNodes.add(n);
                }

                boolean hasRepo = steps.stream().anyMatch(s -> s.startsWith("Repository:"));
                if (hasRepo) {
                    ObjectNode arr = mapper.createObjectNode(); arr.put("type", "arr"); visualNodes.add(arr);
                    ObjectNode db  = mapper.createObjectNode(); db.put("type", "db"); db.put("label", "DB"); visualNodes.add(db);
                }

                ep.set("badges", buildBadges(steps, mapper));

                // Extra badges for upload/validation
                ArrayNode badges = (ArrayNode) ep.get("badges");
                if (ep.get("fileUpload").asBoolean()) {
                    ObjectNode b = mapper.createObjectNode();
                    b.put("cls", "valid-b"); b.put("label", "MultipartFile");
                    badges.add(b);
                }
                if (ep.get("validated").asBoolean()) {
                    ObjectNode b = mapper.createObjectNode();
                    b.put("cls", "valid-b"); b.put("label", "@Valid");
                    badges.add(b);
                }
                if (aspectCount > 0) {
                    ObjectNode b = mapper.createObjectNode();
                    b.put("cls", "aspect-b"); b.put("label", aspectCount + " aspect(s) active");
                    badges.add(b);
                }
            }
        }

        // --- GraphQL ---
        ArrayNode resolvers = root.putArray("graphqlResolvers");
        for (PsiClass r : components.getOrDefault("GraphQLResolvers", Collections.emptyList())) {
            ObjectNode res = resolvers.addObject();
            res.put("name", r.getName());
            ArrayNode fields = res.putArray("fields");
            for (PsiMethod m : r.getMethods()) {
                if (m.getModifierList().hasModifierProperty(PsiModifier.PUBLIC)) {
                    List<String> steps = new ArrayList<>();
                    traceMethod(m, steps, new HashSet<>());

                    ObjectNode f = fields.addObject();
                    f.put("name", m.getName());

                    ArrayNode flow = f.putArray("flow");
                    for (String s : steps) flow.add(s);

                    // Visual nodes
                    ArrayNode visualNodes = f.putArray("visualNodes");
                    ObjectNode resolverNode = mapper.createObjectNode();
                    resolverNode.put("type", "controller");
                    resolverNode.put("label", r.getName());
                    visualNodes.add(resolverNode);

                    for (JsonNode n : buildFlowNodes(steps, mapper)) {
                        visualNodes.add(n);
                    }

                    boolean hasRepo = steps.stream().anyMatch(s -> s.startsWith("Repository:"));
                    if (hasRepo) {
                        ObjectNode arr = mapper.createObjectNode(); arr.put("type", "arr"); visualNodes.add(arr);
                        ObjectNode db  = mapper.createObjectNode(); db.put("type", "db"); db.put("label", "DB"); visualNodes.add(db);
                    }

                    f.set("badges", buildBadges(steps, mapper));
                }
            }
        }

        // --- Scheduled Jobs ---
        ArrayNode jobs = root.putArray("scheduledJobs");
        List<PsiClass> all = new ArrayList<>();
        components.values().forEach(all::addAll);

        for (PsiClass c : all) {
            for (PsiMethod m : c.getMethods()) {
                if (m.hasAnnotation("org.springframework.scheduling.annotation.Scheduled")) {
                    List<String> steps = new ArrayList<>();
                    traceMethod(m, steps, new HashSet<>());

                    ObjectNode job = jobs.addObject();
                    job.put("name", c.getName() + "." + m.getName());

                    ArrayNode flow = job.putArray("flow");
                    for (String s : steps) flow.add(s);

                    // Visual nodes — start with @Scheduled node
                    ArrayNode visualNodes = job.putArray("visualNodes");
                    ObjectNode schedNode = mapper.createObjectNode();
                    schedNode.put("type", "arr"); visualNodes.add(schedNode);

                    for (JsonNode n : buildFlowNodes(steps, mapper)) {
                        visualNodes.add(n);
                    }

                    boolean hasRepo = steps.stream().anyMatch(s -> s.startsWith("Repository:"));
                    if (hasRepo) {
                        ObjectNode arr = mapper.createObjectNode(); arr.put("type", "arr"); visualNodes.add(arr);
                        ObjectNode db  = mapper.createObjectNode(); db.put("type", "db"); db.put("label", "DB"); visualNodes.add(db);
                    }

                    job.set("badges", buildBadges(steps, mapper));
                }
            }
        }

        // --- Event Listeners ---
        ObjectNode events = root.putObject("eventListeners");
        eventListeners.forEach((eventType, listeners) -> {
            ArrayNode arr = events.putArray(eventType);
            for (PsiMethod l : listeners) {
                arr.add(l.getContainingClass().getName() + "." + l.getName());
            }
        });

        // --- Exception Handlers ---
        ArrayNode handlers = root.putArray("exceptionHandlers");
        for (PsiClass advice : components.getOrDefault("Advice", Collections.emptyList())) {
            for (PsiMethod m : advice.getMethods()) {
                if (m.hasAnnotation("org.springframework.web.bind.annotation.ExceptionHandler")) {
                    ObjectNode h = handlers.addObject();
                    h.put("method", m.getName());
                    h.put("advice", advice.getName());
                }
            }
        }

        try {
            return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(root);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize flow to JSON", e);
        }
    }

    private ArrayNode buildFlowNodes(List<String> steps, ObjectMapper mapper) {
        ArrayNode nodes = mapper.createArrayNode();

        for (String step : steps) {
            String type, label;

            if (step.startsWith("[Transactional]")) {
                continue; // emitted as badge only
            } else if (step.startsWith("[Async")) {
                type = "async"; label = "@Async";
            } else if (step.startsWith("⚡ Publishes Event:")) {
                type = "event"; label = step.replace("⚡ Publishes Event: ", "").trim();
                // Shorten FQN to simple name
                if (label.contains(".")) label = label.substring(label.lastIndexOf('.') + 1);
            } else if (step.contains("👂 Triggered Listener:")) {
                type = "service"; label = step.replace("  -> 👂 Triggered Listener: ", "").trim();
            } else if (step.startsWith("Service:")) {
                type = "service"; label = step.replace("Service: ", "").trim();
            } else if (step.startsWith("Repository:")) {
                type = "repository"; label = step.replace("Repository: ", "").trim();
            } else if (step.startsWith("Component:")) {
                type = "external"; label = step.replace("Component: ", "").trim();
            } else if (step.startsWith("ExceptionHandler:")) {
                type = "exception"; label = step.replace("ExceptionHandler: ", "").trim();
            } else if (step.startsWith("GraphQLResolver:")) {
                type = "controller"; label = step.replace("GraphQLResolver: ", "").trim();
            } else {
                type = "external"; label = step;
            }

            // Shorten ClassName.methodName → just ClassName if too long
            if (label.length() > 30) {
                label = label.substring(0, 28) + "…";
            }

            ObjectNode arrow = mapper.createObjectNode();
            arrow.put("type", "arr");
            nodes.add(arrow);

            ObjectNode node = mapper.createObjectNode();
            node.put("type", type);
            node.put("label", label);
            nodes.add(node);
        }

        return nodes;
    }

    private ArrayNode buildBadges(List<String> steps, ObjectMapper mapper) {
        ArrayNode badges = mapper.createArrayNode();
        boolean hasTx    = steps.stream().anyMatch(s -> s.startsWith("[Transactional]"));
        boolean hasAsync = steps.stream().anyMatch(s -> s.startsWith("[Async"));
        boolean hasEvent = steps.stream().anyMatch(s -> s.startsWith("⚡"));

        if (hasTx) {
            ObjectNode b = mapper.createObjectNode();
            b.put("cls", "tx-b"); b.put("label", "@Transactional");
            badges.add(b);
        }
        if (hasAsync) {
            ObjectNode b = mapper.createObjectNode();
            b.put("cls", "async-b"); b.put("label", "@Async");
            badges.add(b);
        }
        if (hasEvent) {
            ObjectNode b = mapper.createObjectNode();
            b.put("cls", "event-b"); b.put("label", "ApplicationEvent");
            badges.add(b);
        }
        return badges;
    }

    // ── Keep all original methods below unchanged ──────────────────────────

    public String analyzeFlow(Project project) {
        StringBuilder sb = new StringBuilder();

        List<PsiClass> filters = components.getOrDefault("Filters", Collections.emptyList());
        List<PsiClass> interceptors = components.getOrDefault("Interceptors", Collections.emptyList());
        if (!filters.isEmpty() || !interceptors.isEmpty()) {
            sb.append("=== Global Request Processing ===\n");
            for (PsiClass filter : filters) sb.append("🛡️ Filter: ").append(filter.getName()).append("\n");
            for (PsiClass inter : interceptors) sb.append("🛡️ Interceptor: ").append(inter.getName()).append("\n");
            sb.append("\n");
        }

        List<PsiClass> controllers = components.getOrDefault("Controllers", Collections.emptyList());
        if (!controllers.isEmpty()) {
            sb.append("=== REST API Flows ===\n");
            for (PsiClass controller : controllers) {
                sb.append("Controller: ").append(controller.getName()).append("\n");
                List<PsiClass> aspects = components.getOrDefault("Aspects", Collections.emptyList());
                if (!aspects.isEmpty()) {
                    sb.append("  (Potential Aspects Active: ").append(aspects.size()).append(")\n");
                }
                for (PsiMethod method : controller.getMethods()) {
                    if (isEndpoint(method)) {
                        sb.append("  Endpoint: ").append(method.getName());
                        if (hasParameterType(method, "org.springframework.web.multipart.MultipartFile")) {
                            sb.append(" (📂 File Upload)");
                        }
                        if (hasAnnotationOnParams(method, "javax.validation.Valid") ||
                                hasAnnotationOnParams(method, "jakarta.validation.Valid")) {
                            sb.append(" (🧪 Validated)");
                        }
                        sb.append("\n");
                        List<String> flow = new ArrayList<>();
                        traceMethod(method, flow, new HashSet<>());
                        printFlow(sb, flow, "    ");
                    }
                }
                sb.append("\n");
            }
        }

        List<PsiClass> graphqlResolvers = components.getOrDefault("GraphQLResolvers", Collections.emptyList());
        if (!graphqlResolvers.isEmpty()) {
            sb.append("=== GraphQL Flows ===\n");
            for (PsiClass resolver : graphqlResolvers) {
                sb.append("Resolver: ").append(resolver.getName()).append("\n");
                for (PsiMethod method : resolver.getMethods()) {
                    if (method.getModifierList().hasModifierProperty(PsiModifier.PUBLIC)) {
                        sb.append("  Field: ").append(method.getName()).append("\n");
                        List<String> flow = new ArrayList<>();
                        traceMethod(method, flow, new HashSet<>());
                        printFlow(sb, flow, "    ");
                    }
                }
                sb.append("\n");
            }
        }

        // 3. Scheduled Jobs
        sb.append("=== Scheduled Jobs ===\n");
        List<PsiClass> allComponents = new ArrayList<>();
        components.values().forEach(allComponents::addAll);
        for (PsiClass component : allComponents) {
            for (PsiMethod method : component.getMethods()) {
                if (method.hasAnnotation("org.springframework.scheduling.annotation.Scheduled")) {
                    sb.append("Job: ").append(component.getName()).append(".").append(method.getName()).append("\n");
                    List<String> flow = new ArrayList<>();
                    traceMethod(method, flow, new HashSet<>());
                    printFlow(sb, flow, "    ");
                    sb.append("\n");
                }
            }
        }

        if (!eventListeners.isEmpty()) {
            sb.append("=== Event Listeners ===\n");
            eventListeners.forEach((eventType, listeners) -> {
                sb.append("Event: ").append(eventType).append("\n");
                for (PsiMethod listener : listeners) {
                    sb.append("  Listener: ").append(listener.getContainingClass().getName())
                            .append(".").append(listener.getName()).append("\n");
                    List<String> flow = new ArrayList<>();
                    traceMethod(listener, flow, new HashSet<>());
                    printFlow(sb, flow, "    ");
                }
                sb.append("\n");
            });
        }

        List<PsiClass> advices = components.getOrDefault("Advice", Collections.emptyList());
        if (!advices.isEmpty()) {
            sb.append("=== Global Exception Handling ===\n");
            for (PsiClass advice : advices) {
                for (PsiMethod method : advice.getMethods()) {
                    if (method.hasAnnotation("org.springframework.web.bind.annotation.ExceptionHandler")) {
                        sb.append("Handler: ").append(method.getName())
                                .append(" (in ").append(advice.getName()).append(")\n");
                    }
                }
            }
        }

        return sb.toString();
    }

    private void printFlow(StringBuilder sb, List<String> flow, String indent) {
        if (flow.isEmpty()) {
            sb.append(indent).append("(No calls detected)\n");
        } else {
            for (String step : flow) {
                sb.append(indent).append("-> ").append(step).append("\n");
            }
        }
    }

    private boolean isEndpoint(PsiMethod method) {
        return method.getModifierList().hasModifierProperty(PsiModifier.PUBLIC)
                && !method.isConstructor();
    }

    private boolean hasParameterType(PsiMethod method, String typeFqn) {
        for (PsiParameter param : method.getParameterList().getParameters()) {
            if (param.getType().getCanonicalText().contains(typeFqn)) return true;
        }
        return false;
    }

    private boolean hasAnnotationOnParams(PsiMethod method, String annotationFqn) {
        for (PsiParameter param : method.getParameterList().getParameters()) {
            if (param.hasAnnotation(annotationFqn)) return true;
        }
        return false;
    }

    private void traceMethod(PsiMethod method, List<String> flow, Set<PsiMethod> visited) {
        if (method == null || visited.contains(method)) return;
        visited.add(method);

        if (method.hasAnnotation("org.springframework.scheduling.annotation.Async")) {
            flow.add("[Async Execution] " + method.getName());
        }
        if (method.hasAnnotation("org.springframework.transaction.annotation.Transactional")) {
            flow.add("[Transactional] " + method.getName());
        }

        PsiCodeBlock body = method.getBody();
        if (body != null) {
            Collection<PsiMethodCallExpression> calls =
                    PsiTreeUtil.findChildrenOfType(body, PsiMethodCallExpression.class);

            for (PsiMethodCallExpression call : calls) {
                PsiMethod calledMethod = call.resolveMethod();

                if (calledMethod != null && "publishEvent".equals(calledMethod.getName())) {
                    PsiExpression[] args = call.getArgumentList().getExpressions();
                    if (args.length > 0) {
                        PsiType eventType = args[0].getType();
                        if (eventType != null) {
                            String eventTypeName = eventType.getCanonicalText();
                            flow.add("⚡ Publishes Event: " + eventTypeName);
                            if (eventListeners.containsKey(eventTypeName)) {
                                for (PsiMethod listener : eventListeners.get(eventTypeName)) {
                                    flow.add("  -> 👂 Triggered Listener: "
                                            + listener.getContainingClass().getName()
                                            + "." + listener.getName());
                                }
                            }
                        }
                    }
                    continue;
                }

                if (calledMethod != null) {
                    PsiClass containingClass = calledMethod.getContainingClass();
                    if (containingClass != null) {
                        String type = getType(containingClass);
                        if (type != null) {
                            String step = type + ": " + containingClass.getName()
                                    + "." + calledMethod.getName();
                            if (calledMethod.hasAnnotation(
                                    "org.springframework.scheduling.annotation.Async")) {
                                step += " (Async ⚡)";
                            }
                            if (!flow.contains(step)) {
                                flow.add(step);
                                if ("Service".equals(type) || "Component".equals(type)
                                        || "GraphQLResolver".equals(type)) {
                                    PsiMethod implMethod = findImplementationMethod(calledMethod);
                                    traceMethod(implMethod != null ? implMethod : calledMethod,
                                            flow, visited);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private PsiMethod findImplementationMethod(PsiMethod interfaceMethod) {
        PsiClass interfaceClass = interfaceMethod.getContainingClass();
        if (interfaceClass == null) return null;

        List<PsiClass> targetClasses = new ArrayList<>();
        targetClasses.addAll(components.getOrDefault("Services", Collections.emptyList()));
        targetClasses.addAll(components.getOrDefault("Components", Collections.emptyList()));
        targetClasses.addAll(components.getOrDefault("GraphQLResolvers", Collections.emptyList()));

        for (PsiClass implClass : targetClasses) {
            if (implClass.isInheritor(interfaceClass, true)) {
                return implClass.findMethodBySignature(interfaceMethod, true);
            }
        }
        return null;
    }

    private String getType(PsiClass psiClass) {
        String qName = psiClass.getQualifiedName();
        if (qName != null) {
            if (classToTypeMap.containsKey(qName)) return classToTypeMap.get(qName);
            if (qName.startsWith("org.springframework.data.jpa.repository") ||
                    qName.startsWith("org.springframework.data.repository")) {
                return "Repository";
            }
        }
        return null;
    }
    private String inferHttpMethod(PsiMethod method) {
        String[] annotations = {
                "GetMapping", "PostMapping", "PutMapping",
                "DeleteMapping", "PatchMapping", "RequestMapping"
        };
        for (String ann : annotations) {
            if (method.hasAnnotation("org.springframework.web.bind.annotation." + ann)) {
                return ann.replace("Mapping", "").toUpperCase();
            }
        }
        return "REQUEST";
    }
}