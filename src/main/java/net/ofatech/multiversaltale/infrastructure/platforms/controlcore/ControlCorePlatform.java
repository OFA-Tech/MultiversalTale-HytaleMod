package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import com.google.auto.service.AutoService;
import net.ofatech.multiversaltale.application.ghost.BlockRefusals;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.application.place.TeleportRequests;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.ActGuards;
import net.ofatech.multiversaltale.domain.ports.game.AirServices;
import net.ofatech.multiversaltale.domain.ports.game.CallDisplay;
import net.ofatech.multiversaltale.domain.ports.game.Claims;
import net.ofatech.multiversaltale.domain.ports.game.Combat;
import net.ofatech.multiversaltale.domain.ports.game.DangerRatings;
import net.ofatech.multiversaltale.domain.ports.game.DangerSources;
import net.ofatech.multiversaltale.domain.ports.game.DangerWarnings;
import net.ofatech.multiversaltale.domain.ports.game.GravityPower;
import net.ofatech.multiversaltale.domain.ports.game.Groups;
import net.ofatech.multiversaltale.domain.ports.game.HelixCoreOffers;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseClaims;
import net.ofatech.multiversaltale.domain.ports.game.MenuPage;
import net.ofatech.multiversaltale.domain.ports.game.NatureBlocks;
import net.ofatech.multiversaltale.domain.ports.game.OtherMovement;
import net.ofatech.multiversaltale.domain.ports.game.PlayerMovement;
import net.ofatech.multiversaltale.domain.ports.game.Players;
import net.ofatech.multiversaltale.domain.ports.game.ProgressSources;
import net.ofatech.multiversaltale.domain.ports.game.RadiationOffers;
import net.ofatech.multiversaltale.domain.ports.game.RadiationPace;
import net.ofatech.multiversaltale.domain.ports.game.RoomWarnings;
import net.ofatech.multiversaltale.domain.ports.game.SkyHistory;
import net.ofatech.multiversaltale.domain.ports.game.StationClaims;
import net.ofatech.multiversaltale.domain.ports.game.StationPage;
import net.ofatech.multiversaltale.domain.ports.game.SuitDisplay;
import net.ofatech.multiversaltale.domain.ports.game.SunOffers;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.game.WrittenCalendar;
import net.ofatech.multiversaltale.domain.ports.mods.ModLookup;
import net.ofatech.multiversaltale.domain.ports.place.DangerTables;
import net.ofatech.multiversaltale.domain.ports.place.OwnWorlds;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;
import net.ofatech.multiversaltale.domain.ports.place.ReturnStore;
import net.ofatech.multiversaltale.domain.ports.place.SkyTables;
import net.ofatech.multiversaltale.domain.ports.place.SuitTables;
import net.ofatech.multiversaltale.domain.ports.place.TimeKeeper;
import net.ofatech.multiversaltale.domain.ports.place.ZoneTables;
import net.ofatech.multiversaltale.domain.ports.platform.CapabilityBinder;
import net.ofatech.multiversaltale.domain.ports.platform.ModPlatform;
import net.ofatech.multiversaltale.domain.ports.system.Log;

@AutoService(ModPlatform.class)
public final class ControlCorePlatform implements ModPlatform {

    @Override
    public String modId() {
        return "OFATech:ControlCore";
    }

    @Override
    public void bind(CapabilityBinder binder) {
        binder.provide(PlaceSettings.class, ControlCoreSettings::connect);
        binder.provide(Combat.class, ControlCoreCombat::connect);
        binder.provide(TeleportRequests.class, ControlCoreTeleportRequests::connect);
        binder.provide(ActGuards.class, () -> ControlCoreActGuards.connect(binder.service(Translations.class)));
        binder.provide(NatureBlocks.class, ControlCoreNatureBlocks::connect);
        binder.provide(Groups.class, ControlCoreGroups::connect);
        binder.provide(Claims.class, ControlCoreClaims::connect);
        binder.provide(PlayerMovement.class, () -> ControlCorePlayerMovement.connect(binder.service(Log.class)));
        binder.provide(BlockRefusals.class, ControlCoreBlockRefusals::connect);
        binder.provide(TimeKeeper.class, ControlCoreTimeKeeper::connect);
        binder.provide(ReturnStore.class, () -> ControlCoreReturnStore.connect(binder.service(Log.class)));
        binder.provide(PlayerKeep.class, () -> ControlCorePlayerKeep.connect(binder.service(Log.class)));
        binder.provide(
                CallDisplay.class,
                () -> ControlCoreCallDisplay.connect(
                        binder.service(Players.class), binder.service(Translations.class)));
        binder.provide(OtherMovement.class, ControlCoreOtherMovement::connect);
        binder.provide(AirServices.class, ControlCoreAirServices::connect);
        binder.provide(WrittenCalendar.class, () -> ControlCoreWrittenCalendar.connect(binder.service(Log.class)));
        binder.provide(SkyTables.class, ControlCoreSkyTables::connect);
        binder.provide(MenuPage.class, ControlCoreMenu::connect);
        binder.provide(StationPage.class, ControlCoreStations::connect);
        binder.provide(StationClaims.class, () -> ControlCoreStationClaims.connect(binder.service(Log.class)));
        binder.provide(LaunchBaseClaims.class, () -> ControlCoreLaunchBaseClaims.connect(binder.service(Log.class)));
        binder.provide(DangerTables.class, ControlCoreDangerTables::connect);
        binder.provide(DangerRatings.class, () -> ControlCoreDangerRatings.connect(binder.service(Log.class)));
        binder.provide(DangerSources.class, () -> ControlCoreDangerSources.connect(binder.service(Log.class)));
        binder.provide(ZoneTables.class, ControlCoreZoneTables::connect);
        binder.provide(SuitTables.class, ControlCoreSuitTables::connect);
        binder.provide(ProgressSources.class, () -> ControlCoreProgressSources.connect(binder.service(Log.class)));
        binder.provide(HelixCoreOffers.class, () -> ControlCoreHelixCore.connect(binder.service(Log.class)));
        binder.provide(
                SunOffers.class,
                () -> ControlCoreTechnicalCore.connect(binder.service(Places.class), binder.service(OwnWorlds.class)));
        binder.provide(GravityPower.class, () -> ControlCoreTechnicalCore.gravity(binder.service(ModLookup.class)));
        binder.provide(RadiationOffers.class, ControlCoreScienceCore::connect);
        binder.provide(RadiationPace.class, ControlCoreScienceCore::pace);
        binder.provide(DangerWarnings.class, () -> ControlCoreWarnings.connect(binder.service(Translations.class)));
        binder.provide(SkyHistory.class, () -> ControlCoreSkyHistory.connect(binder.service(Log.class)));
        binder.provide(RoomWarnings.class, () -> ControlCoreRoomWarnings.connect(binder.service(Translations.class)));
        binder.provide(SuitDisplay.class, () -> ControlCoreSuitDisplay.connect(binder.service(Translations.class)));
    }
}
