package slaylang.interp;

/**
 * Abstracts interactive console input for {@code tea_time <: ... :>} execution.
 */
@FunctionalInterface
public interface InputProvider {
    String readLine();
}
