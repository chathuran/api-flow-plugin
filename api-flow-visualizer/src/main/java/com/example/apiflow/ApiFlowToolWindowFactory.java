package com.example.apiflow;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.psi.PsiClass;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentFactory;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.Map;

public class ApiFlowToolWindowFactory implements ToolWindowFactory {

    @Override
    public void createToolWindowContent(@NotNull Project project, @NotNull ToolWindow toolWindow) {
        ApiFlowWindow myToolWindow = new ApiFlowWindow(project, toolWindow);
        ContentFactory contentFactory = ContentFactory.getInstance();
        Content content = contentFactory.createContent(myToolWindow.getContent(), "", false);
        toolWindow.getContentManager().addContent(content);
    }

    private static class ApiFlowWindow {
        private final JPanel myToolWindowContent;

        public ApiFlowWindow(Project project, ToolWindow toolWindow) {
            myToolWindowContent = new JPanel();
            myToolWindowContent.setLayout(new BorderLayout());

            JPanel buttonPanel = new JPanel();
            JButton scanButton = new JButton("Scan Components");
            JButton flowButton = new JButton("Analyze Flow");
            
            buttonPanel.add(scanButton);
            buttonPanel.add(flowButton);

            JTextArea resultArea = new JTextArea();
            resultArea.setEditable(false);

            scanButton.addActionListener(e -> {
                ComponentScanner scanner = new ComponentScanner();
                Map<String, List<String>> components = scanner.scanComponents(project);
                StringBuilder sb = new StringBuilder();
                
                sb.append("Detected Components:\n\n");
                
                components.forEach((type, list) -> {
                    sb.append(type).append(" (").append(list.size()).append(" found):\n");
                    for (String component : list) {
                        sb.append("  - ").append(component).append("\n");
                    }
                    sb.append("\n");
                });

                resultArea.setText(sb.toString());
            });
            
            flowButton.addActionListener(e -> {
                 ComponentScanner scanner = new ComponentScanner();
                 Map<String, List<PsiClass>> components = scanner.scanComponentClasses(project);
                 
                 FlowAnalyzer analyzer = new FlowAnalyzer(components);
                 String flowResult = analyzer.analyzeFlow(project);
                 
                 resultArea.setText(flowResult);
            });

            myToolWindowContent.add(buttonPanel, BorderLayout.NORTH);
            myToolWindowContent.add(new JScrollPane(resultArea), BorderLayout.CENTER);
        }

        public JPanel getContent() {
            return myToolWindowContent;
        }
    }
}
