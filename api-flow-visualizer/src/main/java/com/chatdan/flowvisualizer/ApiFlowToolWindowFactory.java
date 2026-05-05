package com.chatdan.flowvisualizer;


import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.psi.PsiClass;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentFactory;
import com.intellij.ui.jcef.JBCefBrowser;
import org.jetbrains.annotations.NotNull;

import java.io.InputStream;

import javax.swing.*;
import java.awt.*;
import java.nio.charset.StandardCharsets;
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
        private final JBCefBrowser browser;
        private boolean browserReady = false;
        private String pendingJson = null;

        public ApiFlowWindow(Project project, ToolWindow toolWindow) {
            myToolWindowContent = new JPanel(new BorderLayout());
            System.out.println("DEBUG — ApiFlowWindow");
            // --- Button panel ---
            JPanel buttonPanel = new JPanel();
            JButton scanButton = new JButton("Scan Components");
            JButton flowButton = new JButton("Analyze Flow");
            buttonPanel.add(scanButton);
            buttonPanel.add(flowButton);

            // --- JCEF browser ---
            browser = new JBCefBrowser();

            String html = loadHtmlWithInlinedAssets();
            System.out.println("=== GENERATED HTML ===");
            System.out.println(html);
            System.out.println("=== END HTML ===");
            if (html != null) {
                browser.loadHTML(html, "http://localhost/");
            } else {
                System.err.println("ERROR: Could not load flowVisualizer.html");
            }


            // Simpler: just wait for load via CefLoadHandlerAdapter
            browser.getJBCefClient().addLoadHandler(new org.cef.handler.CefLoadHandlerAdapter() {
                @Override
                public void onLoadEnd(org.cef.browser.CefBrowser b, org.cef.browser.CefFrame frame, int httpStatusCode) {
                    browserReady = true;
                    if (pendingJson != null) {
                        injectData(pendingJson);
                        pendingJson = null;
                    }
                }
            }, browser.getCefBrowser());

            // --- Scan button (unchanged logic, show simple alert) ---
            scanButton.addActionListener(e -> {
                System.out.println("DEBUG — scanButton Clicked");
                ComponentScanner scanner = new ComponentScanner();
                Map<String, List<String>> components = scanner.scanComponents(project);
                StringBuilder sb = new StringBuilder();
                components.forEach((type, list) ->
                        sb.append(type).append(": ").append(list.size()).append(" found\\n"));
                String msg = sb.toString().replace("`", "\\`");
                browser.getCefBrowser().executeJavaScript(
                        "alert(`Detected Components:\\n" + msg + "`);", "", 0);
            });

            // --- Flow button ---
            flowButton.addActionListener(e -> {
                System.out.println("DEBUG — flowButton Clicked");
                ComponentScanner scanner = new ComponentScanner();
                Map<String, List<PsiClass>> components = scanner.scanComponentClasses(project);
                FlowAnalyzer analyzer = new FlowAnalyzer(components);

                try {
                    String json = analyzer.analyzeFlowAsJson(project);
                    if (browserReady) injectData(json);
                    else pendingJson = json;
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(myToolWindowContent,
                        "Failed to serialize flow: " + ex.getMessage());
                }
            });

            myToolWindowContent.add(buttonPanel, BorderLayout.NORTH);
            myToolWindowContent.add(browser.getComponent(), BorderLayout.CENTER);
        }

        private void injectData(String json) {
            // Escape backticks and backslashes for safe JS template literal injection
            String escaped = json
                .replace("\\", "\\\\")
                .replace("`", "\\`")
                .replace("$", "\\$");
            browser.getCefBrowser().executeJavaScript(
                "if(typeof loadFlowData==='function'){loadFlowData(`" + escaped + "`);}", "", 0);
        }

        public JPanel getContent() {
            return myToolWindowContent;
        }

        private String loadHtmlWithInlinedAssets() {
            try {
                String html = readResource("html/flowVisualizer.html");
                if (html == null) return null;

                String css = readResource("html/styles.css");
                String js = readResource("html/scripts.js");

                // Inject CSS into <head> - no escaping
                if (css != null)
                    html = html.replace("</head>", "<style>\n" + css + "\n</style>\n</head>");

                // Inject JS before </body> - no escaping at all, raw JS source
                if (js != null)
                    html = html.replace("</body>", "<script>\n" + js + "\n</script>\n</body>");

                return html;
            } catch (Exception e) {
                e.printStackTrace();
                return null;
            }
        }

        private String readResource(String resourcePath) {
            try (InputStream is = ApiFlowToolWindowFactory.class
                    .getClassLoader()
                    .getResourceAsStream(resourcePath)) {
                if (is == null) {
                    System.err.println("ERROR: Resource not found: " + resourcePath);
                    return null;
                }
                return new String(is.readAllBytes(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                e.printStackTrace();
                return null;
            }
        }
    }

}