package dev.combatai.fabric;

import dev.combatai.core.UniversalCombatBrain;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mod entrypoint. Holds exactly ONE {@link UniversalCombatBrain} per bot entity, regardless of
 * which discipline the bot is currently fighting in.
 *
 * NOT YET WIRED: spawning bot players and turning Decisions into input (movement, attacks, item
 * use) is the version-sensitive integration step and still needs doing once the build resolves.
 */
public final class CombatAiMod implements ModInitializer {
    public static final String MOD_ID = "combat_ai";
    private static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    private static final Map<UUID, UniversalCombatBrain> BRAINS = new ConcurrentHashMap<>();

    @Override
    public void onInitialize() {
        LOG.info("Universal Combat AI loaded: one shared brain per bot, eight disciplines contribute knowledge.");
    }

    public static UniversalCombatBrain brainFor(UUID bot) {
        return BRAINS.computeIfAbsent(bot, id -> new UniversalCombatBrain());
    }

    public static void forget(UUID bot) { BRAINS.remove(bot); }
}
