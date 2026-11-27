import java.awt.Color;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Application entry point for the SlayLang Compiler IDE.
 * Initializes consistent dark cross-platform Swing Look-and-Feel
 * and launches CompilerGUI on the Event Dispatch Thread.
 */
public class Main {
    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            UIManager.put("TabbedPane.background", new Color(0x1E, 0x29, 0x3B));
            UIManager.put("TabbedPane.foreground", new Color(0xF1, 0xF5, 0xF9));
            UIManager.put("TabbedPane.selected", new Color(0x33, 0x41, 0x55));
            UIManager.put("TabbedPane.contentAreaColor", new Color(0x0F, 0x17, 0x2A));
            UIManager.put("TabbedPane.focus", new Color(0x63, 0x66, 0xF1));
            UIManager.put("ComboBox.background", new Color(0x0B, 0x11, 0x20));
            UIManager.put("ComboBox.foreground", new Color(0xF1, 0xF5, 0xF9));
            UIManager.put("ComboBox.selectionBackground", new Color(0x4F, 0x46, 0xE5));
            UIManager.put("ComboBox.selectionForeground", Color.WHITE);
            UIManager.put("SplitPane.background", new Color(0x0F, 0x17, 0x2A));
        } catch (Exception ignored) {
            // Fall back to default Swing Look-and-Feel
        }

        SwingUtilities.invokeLater(() -> {
            CompilerGUI gui = new CompilerGUI();
            gui.setVisible(true);
        });
    }
}
