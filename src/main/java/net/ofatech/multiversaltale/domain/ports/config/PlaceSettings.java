package net.ofatech.multiversaltale.domain.ports.config;

import java.util.List;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.WeatherKind;

/** What the server's admins decide about places. */
public interface PlaceSettings {

    /** How long days on other places last. */
    Realism realism();

    Subscription onRealismChange(Runnable listener);

    /** The highest jump of any place, in blocks. A change is told to {@link #onRealismChange}. */
    default int jumpCap() {
        return 20;
    }

    /** Gives a danger its switch and speed. Ours have them from the start. */
    void offer(Danger danger);

    /** How fast a danger acts; 1 is normal and 0 is switched off. */
    double speed(Danger danger);

    /** How far a call to everyone nearby goes, in blocks. */
    boolean skyEvents();

    /** Whether a death can make a ghost. */
    boolean ghosts();

    /** Whether a realm whose sheet says "death": {} takes every death; off until an admin switches it on. */
    boolean realmsDead();

    /** Whether the example realm {@code multiversaltale:quiet_hollow} is open to players; off by default. */
    boolean exampleRealm();

    /** Told when {@link #exampleRealm} changes; a change takes effect without a restart. */
    Subscription onExampleRealmChange(Runnable listener);

    /** Whether admins may see and visit the counterpart places of another universe; off by default. */
    boolean otherUniverses();

    /** Told when {@link #otherUniverses} changes. */
    Subscription onOtherUniversesChange(Runnable listener);

    /** Blocks a ghost may go from where it died. */
    int ghostRange();

    /** How long a ghost lasts at most; 0 is no limit. */
    int ghostMinutes();

    /** If this kind of weather is switched on. True for a kind we have no switch for. */
    boolean weatherKind(String kind);

    /** Gives another mod's kind its switch. */
    void offerKind(String modId, WeatherKind kind);

    /** Gives another mod's event its switch. */
    void offerEvent(String modId, SkyEvent event);

    /** If this event is switched on. True for one we have no switch for. */
    boolean skyEvent(String id);

    /** Off unless an admin says so; off means no damage and no warning of danger. */
    boolean weatherHurts();

    boolean weatherBreaksBlocks();

    boolean skyNotices();

    /** The player's own choice. */
    boolean skyNoticesFor(PlayerId player);

    /** The player's own choice. */
    boolean lowerStarsFor(PlayerId player);

    /** The player's own choice: planets, moons and stars as cubes, not balls. */
    boolean blockyBodiesFor(PlayerId player);

    boolean seasons();

    boolean seasonCrops();

    /** Zero for the real year, else a shorter one of 8 to 364 days. */
    int yearDays();

    /** The choice "More eclipses": a month of 9 days, and on 5 days the fast line. */
    boolean moreEclipses();

    /** "Our own moon pictures": off until an admin switches it on. */
    default boolean ownMoonPictures() {
        return false;
    }

    /** Sending them failed: {@link #ownMoonPictures} is false until the setting is changed or the server restarts. */
    default void moonPicturesFailed() {}

    int callReach();

    /** Seconds between two emergency calls of one player. */
    int callWait();

    /** Minutes a player has to survive in space before they may go back for free. */
    int survivorWait();

    /** Whether players may travel to places and back while they are in a fight. */
    boolean travelInFights();

    /** Puts a player who drifts off back where they last stood. */
    default boolean safeReturn() {
        return false;
    }

    /** With Cold also on, cold water on a place whose coldest temperature is below 0 C is the strongest cold. Off by default. */
    default boolean coldWater() {
        return false;
    }

    /** Percent of a drifting player's speed lost each second; 0 keeps it, as in space. */
    default int driftDrag() {
        return 0;
    }

    /** Whether a station closes while a body covers it. */
    default boolean stationHits() {
        return true;
    }

    /** How many stations a player may own at once. */
    default int stationLimit() {
        return 1;
    }

    default int stationIron() {
        return 40;
    }

    default int stationCopper() {
        return 20;
    }

    /** Blocks of air a station needs to become a micro-planet. */
    int microPlanetAir();

    /** Blocks of air a basic machine can fill. */
    int roomSize();

    /** How far from its machine a room can reach on each axis, in blocks. */
    int roomReach();

    /** How many blocks each world may search in one tick. */
    int roomSpeed();

    /** Ids of blocks that let air through, besides the ones we know. */
    List<String> leakyBlocks();

    /** @param listener told when any danger is switched or its speed changes */
    Subscription onDangerChange(Runnable listener);
}
