package slaylang;

import slaylang.ide.MainFrame;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Color;
import java.nio.file.Path;

/**
 * Application entry point for the SlayLang Compiler IDE.
 * Initializes the consistent dark cross-platform Swing Look-and-Feel
 * and launches {@link MainFrame} on the Event Dispatch Thread.
 */
public final class IdeMain {
    private IdeMain() {
    }

    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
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
        }

        SwingUtilities.invokeLater(() -> {
            Path root = args.length > 0 ? Path.of(args[0]) : Path.of(".");
            MainFrame gui = new MainFrame(root);
            gui.setVisible(true);
        });
    }
}
