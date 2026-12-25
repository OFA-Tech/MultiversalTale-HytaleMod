package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import net.ofatech.controlcore.api.BlockChangesApi;
import net.ofatech.controlcore.domain.model.block.BlockActor;
import net.ofatech.controlcore.domain.model.block.BlockSpot;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.controlcore.domain.result.Error;
import net.ofatech.controlcore.domain.result.Result;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.NatureBlocks.Changed;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ControlCoreNatureBlocksTest {

    private final List<Object> asked = new ArrayList<>();
    private Result<?> answer = Result.success();

    private final ControlCoreNatureBlocks blocks = new ControlCoreNatureBlocks((BlockChangesApi) Proxy.newProxyInstance(
            BlockChangesApi.class.getClassLoader(), new Class<?>[] {BlockChangesApi.class}, (proxy, method, args) -> {
                asked.addAll(List.of(args));
                return answer;
            }));

    @Test
    void asNatureAndAtTheBlock() {
        blocks.place(new Spot("default", -4, 62, 8), "Ore_Iron_Stone");

        assertThat(asked)
                .containsExactly(
                        BlockActor.nature("ofatech.multiversaltale"),
                        new BlockSpot("default", -4, 62, 8),
                        "Ore_Iron_Stone",
                        0);
    }

    @ParameterizedTest
    @CsvSource({
        "Blocks.Busy, BUSY",
        "Blocks.NotLoaded, NOT_LOADED",
        "Blocks.TurnedOff, OFF",
        "Blocks.WrongThread, WRONG_THREAD",
        "Blocks.Claimed, REFUSED",
        "Blocks.HasContent, REFUSED"
    })
    void aRefusalSaysWhatToDo(String code, Changed expected) {
        answer = Result.failure(Error.forbidden(code, Text.key("k", "no")));

        assertThat(blocks.remove(new Spot("default", 0, 0, 0))).isEqualTo(expected);
        assertThat(blocks.place(new Spot("default", 0, 0, 0), "x")).isEqualTo(expected);
    }
}
