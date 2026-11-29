package slaylang.interp;

/**
 * Abstracts output streaming for {@code spill} and {@code tea_time} prompts.
 */
public interface OutputSink {
    void write(String text);

    void writeln(String text);

    default void newline() {
        writeln("");
    }
}
