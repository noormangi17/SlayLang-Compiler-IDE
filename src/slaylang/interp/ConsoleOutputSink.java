package slaylang.interp;

/**
 * Simple console OutputSink backed by stdout.
 */
public final class ConsoleOutputSink implements OutputSink {
    @Override
    public void write(String text) {
        System.out.print(text);
        System.out.flush();
    }

    @Override
    public void writeln(String text) {
        System.out.println(text);
    }
}
