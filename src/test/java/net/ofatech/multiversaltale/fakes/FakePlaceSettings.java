package net.ofatech.multiversaltale.fakes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;

public final class FakePlaceSettings implements PlaceSettings {

    public final List<Danger> offered = new ArrayList<>();
    public final List<Runnable> listeners = new ArrayList<>();
    public final List<Runnable> realismListeners = new ArrayList<>();
    public Realism realism = Realism.BALANCED;
    public boolean skyEvents = true;
    public boolean skyNotices = true;
    public boolean weatherHurts;
    public boolean weatherBreaksBlocks;
    public final Set<String> offKinds = new HashSet<>();
    public int yearDays;
    public boolean moreEclipses;
    public boolean ownMoonPictures;
    public boolean safeReturn;
    public int jumpCap = 20;
    public int driftDrag;

    @Override
    public int driftDrag() {
        return driftDrag;
    }

    @Override
    public int jumpCap() {
        return jumpCap;
    }

    @Override
    public boolean safeReturn() {
        return safeReturn;
    }

    @Override
    public boolean ownMoonPictures() {
        return ownMoonPictures;
    }

    @Override
    public void moonPicturesFailed() {
        ownMoonPictures = false;
    }

    public boolean seasons = true;
    public boolean seasonCrops = true;
    public int seasonCropsAsked;
    public final java.util.Set<net.ofatech.multiversaltale.domain.model.PlayerId> muted = new java.util.HashSet<>();
    public int callReach = 512;
    public int callWait = 60;
    public boolean travelInFights;
    public int stationIron = 40;
    public int stationCopper = 20;
    public int stationLimit = 1;
    public boolean stationHits = true;
    public int microPlanetAir = 30_000;
    public int survivorWait = 10;
    public int roomSize = 4096;
    public int roomReach = 64;
    public int roomSpeed = 2000;
    public List<String> leakyBlocks = List.of();
    public boolean coldWater;
    /** Ids of dangers whose settings cannot be made. */
    public final Set<String> broken = new HashSet<>();

    private final Map<Danger, Double> speeds = new HashMap<>();

    public void speed(Danger danger, double speed) {
        speeds.put(danger, speed);
        listeners.forEach(Runnable::run);
    }

    @Override
    public void offer(Danger danger) {
        refuse(danger);
        offered.add(danger);
    }

    @Override
    public double speed(Danger danger) {
        refuse(danger);
        return speeds.getOrDefault(danger, 0.0);
    }

    private void refuse(Danger danger) {
        if (broken.contains(danger.id())) {
            throw new IllegalStateException("no setting for " + danger.id());
        }
    }

    @Override
    public Realism realism() {
        return realism;
    }

    @Override
    public Subscription onRealismChange(Runnable listener) {
        realismListeners.add(listener);
        return () -> realismListeners.remove(listener);
    }

    @Override
    public boolean skyEvents() {
        return skyEvents;
    }

    public boolean ghosts;
    public int ghostRange = 32;
    public int ghostMinutes = 10;

    @Override
    public boolean ghosts() {
        return ghosts;
    }

    @Override
    public int ghostRange() {
        return ghostRange;
    }

    @Override
    public int ghostMinutes() {
        return ghostMinutes;
    }

    public boolean realmsDead;

    @Override
    public boolean realmsDead() {
        return realmsDead;
    }

    public boolean exampleRealm;

    @Override
    public boolean exampleRealm() {
        return exampleRealm;
    }

    private final List<Runnable> exampleRealmListeners = new ArrayList<>();

    @Override
    public Subscription onExampleRealmChange(Runnable listener) {
        exampleRealmListeners.add(listener);
        return () -> exampleRealmListeners.remove(listener);
    }

    public void exampleRealm(boolean on) {
        exampleRealm = on;
        exampleRealmListeners.forEach(Runnable::run);
    }

    private boolean otherUniverses;
    private final List<Runnable> otherUniversesListeners = new ArrayList<>();

    @Override
    public boolean otherUniverses() {
        return otherUniverses;
    }

    @Override
    public Subscription onOtherUniversesChange(Runnable listener) {
        otherUniversesListeners.add(listener);
        return () -> otherUniversesListeners.remove(listener);
    }

    public void otherUniverses(boolean on) {
        otherUniverses = on;
        otherUniversesListeners.forEach(Runnable::run);
    }

    public final List<String> offeredKinds = new ArrayList<>();

    @Override
    public void offerKind(String modId, net.ofatech.multiversaltale.domain.model.sky.WeatherKind kind) {
        offeredKinds.add(modId + " " + kind.id());
    }

    @Override
    public boolean weatherKind(String kind) {
        return !offKinds.contains(kind);
    }

    public final java.util.Set<String> offEvents = new java.util.HashSet<>();
    public final java.util.Set<String> offeredEvents = new java.util.LinkedHashSet<>();

    @Override
    public void offerEvent(String modId, net.ofatech.multiversaltale.domain.model.sky.SkyEvent event) {
        offeredEvents.add(modId + " " + event.id());
    }

    @Override
    public boolean skyEvent(String id) {
        return !offEvents.contains(id);
    }

    @Override
    public boolean weatherBreaksBlocks() {
        return weatherBreaksBlocks;
    }

    @Override
    public boolean weatherHurts() {
        return weatherHurts;
    }

    @Override
    public boolean skyNotices() {
        return skyNotices;
    }

    @Override
    public int yearDays() {
        return yearDays;
    }

    @Override
    public boolean lowerStarsFor(net.ofatech.multiversaltale.domain.model.PlayerId player) {
        return true;
    }

    @Override
    public boolean blockyBodiesFor(net.ofatech.multiversaltale.domain.model.PlayerId player) {
        return false;
    }

    @Override
    public boolean skyNoticesFor(net.ofatech.multiversaltale.domain.model.PlayerId player) {
        return !muted.contains(player);
    }

    @Override
    public boolean seasons() {
        return seasons;
    }

    @Override
    public boolean seasonCrops() {
        seasonCropsAsked++;
        return seasonCrops;
    }

    @Override
    public boolean moreEclipses() {
        return moreEclipses;
    }

    @Override
    public int callReach() {
        return callReach;
    }

    @Override
    public int callWait() {
        return callWait;
    }

    @Override
    public int survivorWait() {
        return survivorWait;
    }

    @Override
    public int roomSize() {
        return roomSize;
    }

    @Override
    public int roomReach() {
        return roomReach;
    }

    @Override
    public int roomSpeed() {
        return roomSpeed;
    }

    @Override
    public List<String> leakyBlocks() {
        return leakyBlocks;
    }

    @Override
    public boolean coldWater() {
        return coldWater;
    }

    @Override
    public boolean travelInFights() {
        return travelInFights;
    }

    @Override
    public Subscription onDangerChange(Runnable listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    @Override
    public int stationIron() {
        return stationIron;
    }

    @Override
    public int stationCopper() {
        return stationCopper;
    }

    @Override
    public boolean stationHits() {
        return stationHits;
    }

    @Override
    public int stationLimit() {
        return stationLimit;
    }

    @Override
    public int microPlanetAir() {
        return microPlanetAir;
    }
}
