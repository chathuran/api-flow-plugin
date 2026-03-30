package com.chatdan.flowvisualizer;

import com.intellij.openapi.project.Project;
import com.intellij.psi.JavaPsiFacade;
import com.intellij.psi.PsiClass;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.psi.search.searches.AnnotatedElementsSearch;
import com.intellij.psi.search.searches.ClassInheritorsSearch;
import com.intellij.util.Query;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class ComponentScanner {

    public Map<String, List<String>> scanComponents(Project project) {
        Map<String, List<PsiClass>> classesMap = scanComponentClasses(project);
        Map<String, List<String>> namesMap = new HashMap<>();
        
        classesMap.forEach((type, classes) -> {
            namesMap.put(type, classes.stream()
                    .map(PsiClass::getQualifiedName)
                    .collect(Collectors.toList()));
        });
        return namesMap;
    }

    public Map<String, List<PsiClass>> scanComponentClasses(Project project) {
        Map<String, List<PsiClass>> components = new HashMap<>();
        
        // --- Core Layers ---
        components.put("Controllers", findAnnotatedClasses(project, 
            "org.springframework.stereotype.Controller", 
            "org.springframework.web.bind.annotation.RestController"));
            
        components.put("Services", findAnnotatedClasses(project, 
            "org.springframework.stereotype.Service"));
            
        components.put("Components", findAnnotatedClasses(project, 
            "org.springframework.stereotype.Component"));

        // --- Repositories ---
        List<PsiClass> repositories = findAnnotatedClasses(project, "org.springframework.stereotype.Repository");
        repositories.addAll(findInheritedClasses(project, 
            "org.springframework.data.jpa.repository.JpaRepository",
            "org.springframework.data.repository.CrudRepository"));
        components.put("Repositories", deduplicate(repositories));
        
        // --- External ---
        components.put("ExternalClients", findAnnotatedClasses(project,
            "org.springframework.cloud.openfeign.FeignClient"));

        // --- AOP ---
        components.put("Aspects", findAnnotatedClasses(project, 
            "org.aspectj.lang.annotation.Aspect"));

        // --- Exception Handling ---
        components.put("Advice", findAnnotatedClasses(project, 
            "org.springframework.web.bind.annotation.ControllerAdvice",
            "org.springframework.web.bind.annotation.RestControllerAdvice"));

        // --- Security & Filters ---
        components.put("Filters", findInheritedClasses(project, "javax.servlet.Filter", "jakarta.servlet.Filter"));
        components.put("Interceptors", findInheritedClasses(project, "org.springframework.web.servlet.HandlerInterceptor"));

        // --- GraphQL ---
        components.put("GraphQLResolvers", findInheritedClasses(project, 
            "graphql.kickstart.tools.GraphQLQueryResolver",
            "graphql.kickstart.tools.GraphQLMutationResolver"));

        // --- Validation ---
        components.put("Validators", findInheritedClasses(project, "org.springframework.validation.Validator"));

        return components;
    }

    private List<PsiClass> deduplicate(List<PsiClass> list) {
        List<PsiClass> unique = new ArrayList<>();
        List<String> seenNames = new ArrayList<>();
        for (PsiClass item : list) {
            String name = item.getQualifiedName();
            if (name != null && !seenNames.contains(name)) {
                unique.add(item);
                seenNames.add(name);
            }
        }
        return unique;
    }

    private List<PsiClass> findAnnotatedClasses(Project project, String... annotationNames) {
        List<PsiClass> componentClasses = new ArrayList<>();
        JavaPsiFacade facade = JavaPsiFacade.getInstance(project);
        GlobalSearchScope scope = GlobalSearchScope.projectScope(project);

        for (String annotationName : annotationNames) {
            PsiClass annotationClass = facade.findClass(annotationName, GlobalSearchScope.allScope(project));
            if (annotationClass != null) {
                Query<PsiClass> query = AnnotatedElementsSearch.searchPsiClasses(annotationClass, scope);
                query.forEach(psiClass -> {
                    if (psiClass != null && !componentClasses.contains(psiClass)) {
                        componentClasses.add(psiClass);
                    }
                    return true;
                });
            }
        }
        return componentClasses;
    }

    private List<PsiClass> findInheritedClasses(Project project, String... interfaceNames) {
        List<PsiClass> componentClasses = new ArrayList<>();
        JavaPsiFacade facade = JavaPsiFacade.getInstance(project);
        GlobalSearchScope scope = GlobalSearchScope.projectScope(project);

        for (String interfaceName : interfaceNames) {
            PsiClass interfaceClass = facade.findClass(interfaceName, GlobalSearchScope.allScope(project));
            if (interfaceClass != null) {
                Query<PsiClass> query = ClassInheritorsSearch.search(interfaceClass, scope, true);
                query.forEach(psiClass -> {
                    if (psiClass != null && !componentClasses.contains(psiClass)) {
                        componentClasses.add(psiClass);
                    }
                    return true;
                });
            }
        }
        return componentClasses;
    }
}
