package net.ofatech.multiversaltale.domain.model.base;

/**
 * How placing or removing a launch base ended.
 *
 * @param what the block or thing in the way, for {@link End#IN_THE_WAY}, {@link End#NO_GROUND} and
 *     {@link End#CHANGED}; for {@link End#ASK} the id of the base asked about
 */
public record BaseResult(End end, String what) {

    public enum End {
        PLACED,
        REMOVED,
        /** Removing needs a yes. */
        ASK,
        NOT_ALLOWED,
        NOT_ONLINE,
        WRONG_WORLD,
        IN_THE_WAY,
        NO_GROUND,
        CLAIM,
        BUSY,
        NO_BASE,
        CHANGED,
        FAILED,
        UNREADABLE
    }

    public static BaseResult of(End end) {
        return new BaseResult(end, "");
    }
}
