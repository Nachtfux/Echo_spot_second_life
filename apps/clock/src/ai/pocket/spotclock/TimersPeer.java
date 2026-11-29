package ai.pocket.spotclock;

/**
 * The Timers broadcasts from apps holding ai.pocket.permission.SPOT (Spot Voice's fallback when
 * ClockApi is unreachable). Same handlers; a sender holding both permissions reaches both
 * receivers, which is harmless because every handler is idempotent.
 */
public class TimersPeer extends Timers {
}
