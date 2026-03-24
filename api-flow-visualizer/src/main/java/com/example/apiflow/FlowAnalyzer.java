package com.example.apiflow;

import com.intellij.openapi.project.Project;
import com.intellij.psi.*;
import com.intellij.psi.util.PsiTreeUtil;
import java.util.*;
import java.util.stream.Collectors;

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

    public String analyzeFlow(Project project) {
        StringBuilder sb = new StringBuilder();
        
        // 0. Global Interceptors & Filters
        List<PsiClass> filters = components.getOrDefault("Filters", Collections.emptyList());
        List<PsiClass> interceptors = components.getOrDefault("Interceptors", Collections.emptyList());
        if (!filters.isEmpty() || !interceptors.isEmpty()) {
            sb.append("=== Global Request Processing ===\n");
            for (PsiClass filter : filters) sb.append("🛡️ Filter: ").append(filter.getName()).append("\n");
            for (PsiClass inter : interceptors) sb.append("🛡️ Interceptor: ").append(inter.getName()).append("\n");
            sb.append("\n");
        }

        // 1. Analyze Controllers (REST Endpoints)
        List<PsiClass> controllers = components.getOrDefault("Controllers", Collections.emptyList());
        if (!controllers.isEmpty()) {
            sb.append("=== REST API Flows ===\n");
            for (PsiClass controller : controllers) {
                sb.append("Controller: ").append(controller.getName()).append("\n");
                
                // Check for AOP Aspects that might apply (simplified)
                List<PsiClass> aspects = components.getOrDefault("Aspects", Collections.emptyList());
                if (!aspects.isEmpty()) {
                    sb.append("  (Potential Aspects Active: ").append(aspects.size()).append(")\n");
                }

                for (PsiMethod method : controller.getMethods()) {
                    if (isEndpoint(method)) {
                        sb.append("  Endpoint: ").append(method.getName());
                        
                        // Check for File Upload
                        if (hasParameterType(method, "org.springframework.web.multipart.MultipartFile")) {
                            sb.append(" (📂 File Upload)");
                        }
                        
                        // Check for Validation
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

        // 2. GraphQL Flows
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
        
        // 4. Event Listeners
        if (!eventListeners.isEmpty()) {
            sb.append("=== Event Listeners ===\n");
            eventListeners.forEach((eventType, listeners) -> {
                sb.append("Event: ").append(eventType).append("\n");
                for (PsiMethod listener : listeners) {
                    sb.append("  Listener: ").append(listener.getContainingClass().getName()).append(".").append(listener.getName()).append("\n");
                    List<String> flow = new ArrayList<>();
                    traceMethod(listener, flow, new HashSet<>());
                    printFlow(sb, flow, "    ");
                }
                sb.append("\n");
            });
        }
        
        // 5. Exception Handlers
        List<PsiClass> advices = components.getOrDefault("Advice", Collections.emptyList());
        if (!advices.isEmpty()) {
            sb.append("=== Global Exception Handling ===\n");
            for (PsiClass advice : advices) {
                 for (PsiMethod method : advice.getMethods()) {
                     if (method.hasAnnotation("org.springframework.web.bind.annotation.ExceptionHandler")) {
                         sb.append("Handler: ").append(method.getName()).append(" (in ").append(advice.getName()).append(")\n");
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
        if (method == null || visited.contains(method)) {
            return;
        }
        visited.add(method);

        // Async Check
        if (method.hasAnnotation("org.springframework.scheduling.annotation.Async")) {
            flow.add("[Async Execution] " + method.getName());
        }
        
        // Transactional Check
        if (method.hasAnnotation("org.springframework.transaction.annotation.Transactional")) {
             flow.add("[Transactional] " + method.getName());
        }

        PsiCodeBlock body = method.getBody();
        if (body != null) {
            Collection<PsiMethodCallExpression> calls = PsiTreeUtil.findChildrenOfType(body, PsiMethodCallExpression.class);
            
            for (PsiMethodCallExpression call : calls) {
                PsiMethod calledMethod = call.resolveMethod();
                
                // Event Publishing
                if (calledMethod != null && "publishEvent".equals(calledMethod.getName())) {
                     PsiExpression[] args = call.getArgumentList().getExpressions();
                     if (args.length > 0) {
                         PsiType eventType = args[0].getType();
                         if (eventType != null) {
                             String eventTypeName = eventType.getCanonicalText();
                             flow.add("⚡ Publishes Event: " + eventTypeName);
                             if (eventListeners.containsKey(eventTypeName)) {
                                 for (PsiMethod listener : eventListeners.get(eventTypeName)) {
                                     flow.add("  -> 👂 Triggered Listener: " + listener.getContainingClass().getName() + "." + listener.getName());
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
                            String step = type + ": " + containingClass.getName() + "." + calledMethod.getName();
                            
                            if (calledMethod.hasAnnotation("org.springframework.scheduling.annotation.Async")) {
                                step += " (Async ⚡)";
                            }
                            
                            if (!flow.contains(step)) {
                                flow.add(step);
                                
                                // Dive deeper
                                if ("Service".equals(type) || "Component".equals(type) || "GraphQLResolver".equals(type)) {
                                    PsiMethod implMethod = findImplementationMethod(calledMethod);
                                    if (implMethod != null) {
                                        traceMethod(implMethod, flow, visited);
                                    } else {
                                        traceMethod(calledMethod, flow, visited);
                                    }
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
            if (classToTypeMap.containsKey(qName)) {
                return classToTypeMap.get(qName);
            }
            if (qName.startsWith("org.springframework.data.jpa.repository") || 
                qName.startsWith("org.springframework.data.repository")) {
                return "Repository";
            }
        }
        return null;
    }
}
