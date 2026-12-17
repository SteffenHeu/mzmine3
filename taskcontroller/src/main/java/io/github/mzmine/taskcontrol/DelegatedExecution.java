package io.github.mzmine.taskcontrol;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Keeps public feedback and decisions local to one delegated job. */
public final class DelegatedExecution {

  private static final ScopedValue<DelegatedExecution> CURRENT = ScopedValue.newInstance();
  private final AtomicReference<String> stopReason = new AtomicReference<>();
  private final AtomicReference<String> warning = new AtomicReference<>();

  /**
   * Reports a non-blocking warning without requesting a user decision.
   *
   * @param summary public summary without private names, paths or dialog contents
   */
  public void reportWarning(final @NotNull String summary) {
    warning.compareAndSet(null, summary);
  }

  /** @return the first public warning from this job, if any */
  public @Nullable String warning() {
    return warning.get();
  }

  /**
   * @param action job submission or task execution to run with this decision context
   * @param <T> result type of the action
   * @return the action result
   */
  public <T> T call(final @NotNull Supplier<T> action) {
    return ScopedValue.where(CURRENT, this).call(action::get);
  }

  /** @return the delegated job bound to this thread, or null for normal desktop execution */
  public static @Nullable DelegatedExecution current() {
    return CURRENT.isBound() ? CURRENT.get() : null;
  }

  /** @return the first decision needed to proceed, or null while the job can run */
  public @Nullable String stopReason() {
    return stopReason.get();
  }

  /**
   * Stops the current delegated job at a decision point. Normal execution can show its dialog.
   *
   * @param reason public guidance for a revised submission, without private input or dialog text
   * @throws DecisionRequiredException if running a delegated job
   */
  public static void requireUserDecision(final @NotNull String reason) {
    final var execution = current();
    if (execution != null) {
      final String firstReason = execution.stopReason.updateAndGet(previous ->
          previous == null ? reason : previous);
      throw new DecisionRequiredException(firstReason);
    }
  }

  /** Indicates that a delegated job stopped for a user decision. */
  public static final class DecisionRequiredException extends RuntimeException {

    private DecisionRequiredException(final @NotNull String reason) {
      super(reason);
    }
  }
}
