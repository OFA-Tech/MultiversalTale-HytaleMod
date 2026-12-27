package net.ofatech.multiversaltale.domain.model.space;

/** A gravity handoff protects one landing, and leaving weight spends that protection for the current fall. */
public final class GravityLanding {
    private enum State {
        READY,
        PROTECTED,
        SPENT
    }

    private State state = State.READY;

    public void braked() {
        if (state == State.READY) {
            state = State.PROTECTED;
        }
    }

    public boolean filterFall() {
        if (state != State.PROTECTED) {
            return false;
        }
        state = State.SPENT;
        return true;
    }

    public void released() {
        if (state == State.PROTECTED) {
            state = State.SPENT;
        }
    }

    public void landed() {
        state = State.READY;
    }
}
