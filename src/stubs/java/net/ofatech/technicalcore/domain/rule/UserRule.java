package net.ofatech.technicalcore.domain.rule;

public interface UserRule {
    long wants(BlockView view);

    void got(long joules, BlockView view);
}
