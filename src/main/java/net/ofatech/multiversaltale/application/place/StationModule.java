package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.api.GhostsApi;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.application.sky.SkySettings;
import net.ofatech.multiversaltale.domain.event.PlayerJoined;
import net.ofatech.multiversaltale.domain.event.ServerStarted;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.model.station.LinkChoice;
import net.ofatech.multiversaltale.domain.model.station.LinkPreview;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Combat;
import net.ofatech.multiversaltale.domain.ports.game.LooseThings;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.Players;
import net.ofatech.multiversaltale.domain.ports.game.StationClaims;
import net.ofatech.multiversaltale.domain.ports.game.StationMenu;
import net.ofatech.multiversaltale.domain.ports.game.StationPage;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.multiversaltale.domain.result.Result;
import net.ofatech.sciencecore.domain.science.Unit;

/** Connects the stations to travel, to weight in their rooms and to the page. */
@AutoService(FeatureModule.class)
public final class StationModule implements FeatureModule, StationMenu {

    private final Stations stations;
    private final Travel travel;
    private final PlacesModule places;
    private final Places sheets;
    private final DriftModule drifting;
    private final Players players;
    private final Translations translations;
    private final LooseThings looseThings;
    private final Messenger messenger;
    private final GhostsApi ghosts;
    private final SpaceAreas areas;
    private final StationHits hits;
    private final StationLinks links;
    private final Rooms rooms;
    private final Clock clock;
    private StationShrink shrink;
    private Subscription told = () -> {};

    private Subscription shown = () -> {};
    private Subscription booted = () -> {};

    public StationModule(
            Stations stations,
            Travel travel,
            PlacesModule places,
            Places sheets,
            DriftModule drifting,
            Players players,
            Translations translations,
            LooseThings looseThings,
            Messenger messenger,
            GhostsApi ghosts,
            SpaceAreas areas,
            StationHits hits,
            StationLinks links,
            Rooms rooms,
            Clock clock) {
        this.stations = stations;
        this.travel = travel;
        this.places = places;
        this.sheets = sheets;
        this.drifting = drifting;
        this.players = players;
        this.translations = translations;
        this.looseThings = looseThings;
        this.messenger = messenger;
        this.ghosts = ghosts;
        this.areas = areas;
        this.hits = hits;
        this.links = links;
        this.rooms = rooms;
        this.clock = clock;
    }

    @Override
    public void setup(ModuleContext context) {
        places.stations(stations);
    }

    @Override
    public void start(ModuleContext context) {
        Combat fights = context.capabilities().find(Combat.class).orElse(player -> false);
        stations.use(
                fights,
                context.capabilities().find(PlaceSettings.class).orElse(null),
                context.capabilities().find(StationClaims.class).orElse(null),
                hits);
        drifting.crossWith(new DriftModule.Areas() {
            @Override
            public Optional<SpaceAreas.Step> step(PlayerId player, Spot feet, double seconds) {
                Optional<SpaceAreas.Step> step = areas.step(player, feet, seconds);
                if (step.filter(found -> found.kind() == SpaceAreas.Step.Kind.MOVE)
                        .isPresent()) {
                    hits.closedAt(feet).ifPresent(station -> hits.movedOut(player, station));
                }
                return step;
            }

            @Override
            public void forget(PlayerId player) {
                areas.forget(player);
            }

            @Override
            public Optional<List<Body>> bodies(Spot feet) {
                return areas.bodies(feet);
            }

            @Override
            public List<OpenSpace.Seen> view(Spot feet) {
                return areas.view(feet);
            }

            @Override
            public void stuck(PlayerId player) {
                messenger.send(player, translations.text(player, "multiversaltale.space.notmoved"));
            }
        });
        areas.stationsAt(stations::at);
        areas.bar(feet -> hits.closedAt(feet)
                .flatMap(station ->
                        hits.covering(station).flatMap(hit -> areas.outTo(hits.movedOutBody(station, hit)))));
        EdgeThings edge = new EdgeThings(areas, hits::closedFor);
        looseThings.everyTick(world -> {
            hits.check();
            shrink.tick(world);
            return edge.tick(world);
        });
        PlaceSettings chosen = context.capabilities().find(PlaceSettings.class).orElse(null);
        booted = context.events().subscribe(ServerStarted.class, event -> {
            stations.recover();
            areas.build(Optional.ofNullable(chosen).flatMap(SkySettings::rules));
        });
        if (chosen != null) {
            hits.use(chosen::stationHits);
        }
        shrink = new StationShrink(
                stations, rooms, sheets, chosen, clock, players, messenger, translations, context.log());
        told = context.events().subscribe(PlayerJoined.class, event -> {
            hits.joined(event.player().id());
            shrink.warnJoin(event.player().id());
        });
        context.capabilities().find(StationPage.class).ifPresent(page -> shown = page.show(this));
    }

    @Override
    public void shutdown() {
        shown.close();
        booted.close();
        told.close();
    }

    @Override
    public List<Station> stations(PlayerId viewer) {
        return stations.all().stream()
                .filter(station -> station.has(viewer) || stations.manages(viewer, station))
                .toList();
    }

    @Override
    public boolean manages(PlayerId viewer, Station station) {
        return stations.manages(viewer, station);
    }

    @Override
    public Optional<String> notice(PlayerId viewer, Station station) {
        return hits.notice(viewer, station);
    }

    @Override
    public String nameOf(PlayerId player) {
        return players.find(player)
                .map(PlayerInfo::name)
                .or(() -> stations.nameOf(player))
                .orElseGet(() -> player.value().toString().substring(0, 8));
    }

    @Override
    public List<PlayerInfo> others(PlayerId viewer) {
        return players.online().stream()
                .filter(other -> !other.id().equals(viewer))
                .sorted(Comparator.comparing(PlayerInfo::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Override
    public String price(PlayerId viewer) {
        return text(viewer, "cost")
                .replace("{iron}", String.valueOf(stations.iron()))
                .replace("{copper}", String.valueOf(stations.copper()));
    }

    /** The answer also reaches the chat when it comes later than the click. */
    @Override
    public CompletableFuture<String> create(PlayerId player, String name) {
        if (ghosts.isGhost(player)) {
            return CompletableFuture.completedFuture(text(player, "ghost"));
        }
        players.find(player).ifPresent(found -> stations.remember(player, found.name()));
        CompletableFuture<String> answer =
                stations.create(player, name).thenApply(result -> said(player, result, "created"));
        if (answer.isDone()) {
            return answer;
        }
        answer.thenAccept(words -> messenger.send(player, words));
        return CompletableFuture.completedFuture(text(player, "building"));
    }

    @Override
    public CompletableFuture<String> go(PlayerId player, String station) {
        Optional<Station> found = stations.all().stream()
                .filter(one -> one.id().equals(station) && stations.mayVisit(player, one))
                .findFirst();
        Optional<Spot> arrival = found.flatMap(stations::arrival);
        if (arrival.isEmpty()) {
            return CompletableFuture.completedFuture(text(player, "unknown"));
        }
        if (hits.covering(found.orElseThrow()).isPresent()) {
            return CompletableFuture.completedFuture(
                    hits.notice(player, found.orElseThrow()).orElse(""));
        }
        places.reported(
                player, sheets.get(Stations.OPEN_SPACE), travel.goNear(player, Stations.OPEN_SPACE, arrival.get()));
        return CompletableFuture.completedFuture("");
    }

    @Override
    public String rename(PlayerId player, String station, String name) {
        if (ghosts.isGhost(player)) {
            return text(player, "ghost");
        }
        return changed(player, station, stations.rename(player, station, name), "renamed");
    }

    @Override
    public String invite(PlayerId player, String station, PlayerId other) {
        if (ghosts.isGhost(player)) {
            return text(player, "ghost");
        }
        Optional<PlayerInfo> online = Optional.ofNullable(other).flatMap(players::find);
        if (online.isEmpty()) {
            return text(player, "nobody");
        }
        stations.remember(other, online.get().name());
        return said(player, stations.invite(player, station, other), "invited");
    }

    @Override
    public String remove(PlayerId player, String station, PlayerId member) {
        if (ghosts.isGhost(player)) {
            return text(player, "ghost");
        }
        return member == null
                ? text(player, "nobody")
                : changed(
                        player,
                        station,
                        stations.remove(player, station, member),
                        player.equals(member) ? "left" : "removed");
    }

    @Override
    public String handOver(PlayerId player, String station, PlayerId member) {
        if (ghosts.isGhost(player)) {
            return text(player, "ghost");
        }
        return member == null
                ? text(player, "nobody")
                : said(player, stations.handOver(player, station, member), "handed");
    }

    @Override
    public String close(PlayerId player, String station) {
        if (ghosts.isGhost(player)) {
            return text(player, "ghost");
        }
        return changed(player, station, stations.close(player, station), "closed");
    }

    /** Km above which a distance is said in AU; no planet's moons are this far from it. */
    private static final double IN_AU = 1e7;

    @Override
    public Map<String, String> follows(PlayerId viewer, String station) {
        Result<List<LinkChoice>> choices = links.choices(viewer, station);
        if (choices.isFailure()) {
            return Map.of();
        }
        Map<String, String> named = new LinkedHashMap<>();
        named.put("", text(viewer, "follow.nothing"));
        choices.value().forEach(choice -> {
            double au = choice.km() / Unit.ASTRONOMICAL_UNIT.to(Unit.KILOMETRE, 1);
            String far = choice.km() < IN_AU
                    ? Math.round(choice.km()) + " km"
                    : translations
                            .text(viewer, "multiversaltale.places.au")
                            .replace("{n}", String.format(Locale.ROOT, "%.2f", au));
            named.put(choice.body(), bodyName(viewer, choice.body()) + ", " + far);
        });
        return named;
    }

    private String bodyName(PlayerId viewer, String body) {
        Optional<Station> planet = stations.all().stream()
                .filter(station -> station.id().equals(body))
                .findFirst();
        if (planet.isPresent()) {
            return planet.get().name();
        }
        return body.isEmpty()
                ? text(viewer, "follow.nothing")
                : sheets.get(body)
                        .map(sheet -> translations.text(viewer, sheet.name()))
                        .orElseGet(() -> body.substring(body.indexOf(':') + 1));
    }

    @Override
    public CompletableFuture<String> preview(PlayerId player, String station, String body) {
        CompletableFuture<String> answer = links.preview(player, station, body)
                .thenApply(result -> result.isFailure() ? said(player, result, "") : words(player, result.value()));
        if (!answer.isDone()) {
            answer.thenAccept(words -> messenger.send(player, words));
        }
        return answer;
    }

    private String words(PlayerId viewer, LinkPreview preview) {
        String hit = preview.hit()
                .map(next -> text(viewer, next.closes() ? "follow.hit" : "follow.sudden")
                        .replace("{by}", bodyName(viewer, next.body()))
                        .replace(
                                "{time}",
                                next.inSeconds() < 3_600
                                        ? (int) Math.ceil(next.inSeconds() / 60) + " min"
                                        : Math.round(next.inSeconds() / 3_600) + " h"))
                .orElseGet(() -> text(viewer, preview.body().isEmpty() ? "follow.nohit" : "follow.never"));
        return text(viewer, "follow.preview")
                .replace("{body}", bodyName(viewer, preview.body()))
                .replace("{light}", String.valueOf(Math.round(preview.sunlight())))
                .replace(
                        "{warmth}",
                        text(viewer, "follow." + preview.warmth().name().toLowerCase(Locale.ROOT)))
                .replace("{hit}", hit);
    }

    @Override
    public String follow(PlayerId player, String station, String body) {
        if (ghosts.isGhost(player)) {
            return text(player, "ghost");
        }
        return said(player, links.follow(player, station, body), "follows");
    }

    @Override
    public String working(PlayerId player) {
        return text(player, "follow.working");
    }

    @Override
    public String again(PlayerId player) {
        return text(player, "follow.again");
    }

    /** A change the claim did not follow is kept, and both who made it and the owner hear that the land lags. */
    private String changed(PlayerId actor, String id, Result<Station> result, String done) {
        if (result.isFailure() || !stations.behind(id)) {
            return said(actor, result, "left".equals(done) ? "removed" : done);
        }
        PlayerId owner = result.value().owner();
        if (!owner.equals(actor) && players.find(owner).isPresent()) {
            messenger.send(
                    owner,
                    "left".equals(done)
                            ? text(owner, "left_owner_behind").replace("{player}", nameOf(actor))
                            : text(owner, done + "_behind"));
        }
        return text(actor, done + "_behind");
    }

    String text(PlayerId player, String key) {
        return translations.text(player, "multiversaltale.station." + key);
    }

    private String said(PlayerId player, Result<?> result, String done) {
        return text(
                player,
                result.isSuccess()
                        ? done
                        : result.error().code().replace("Station.", "").toLowerCase(Locale.ROOT));
    }
}
