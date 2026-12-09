package dev.combatai.fabric;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.combatai.core.Discipline;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Locale;

/**
 * Entrypoint. Commands (ops only):
 *   /combatai attach <player> <discipline>   drive an existing player entity (e.g. a Carpet fake player)
 *   /combatai detach <player>
 *   /combatai status
 * Spawn the bot first, e.g. with Carpet: /player Bot1 spawn
 */
public final class CombatAiMod implements ModInitializer {
    public static final String MOD_ID = "combat_ai";
    private static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    private static final BotManager BOTS = new BotManager();

    public static BotManager bots() { return BOTS; }

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(BOTS::tick);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> BOTS.onDamage(entity, blocked));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> register(dispatcher));
        LOG.info("Universal Combat AI loaded: one shared brain per bot, eight disciplines contribute knowledge.");
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("combatai")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("attach")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .then(Commands.argument("discipline", StringArgumentType.word())
                                        .executes(c -> {
                                            String name = StringArgumentType.getString(c, "player");
                                            String disc = StringArgumentType.getString(c, "discipline").toUpperCase(Locale.ROOT);
                                            Discipline d;
                                            try { d = Discipline.valueOf(disc); }
                                            catch (IllegalArgumentException e) {
                                                c.getSource().sendFailure(Component.literal("Unknown discipline " + disc
                                                        + ". Options: " + List.of(Discipline.values())));
                                                return 0;
                                            }
                                            BOTS.attach(name, d);
                                            c.getSource().sendSuccess(() -> Component.literal("Attached " + name + " as " + d), false);
                                            return 1;
                                        }))))
                .then(Commands.literal("detach")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .executes(c -> {
                                    String name = StringArgumentType.getString(c, "player");
                                    boolean ok = BOTS.detach(name);
                                    c.getSource().sendSuccess(() -> Component.literal(ok ? "Detached " + name : name + " was not attached"), false);
                                    return ok ? 1 : 0;
                                })))
                .then(Commands.literal("status")
                        .executes(c -> {
                            List<String> lines = BOTS.describe();
                            c.getSource().sendSuccess(() -> Component.literal(lines.isEmpty() ? "No bots attached" : String.join("\n", lines)), false);
                            return 1;
                        })));
    }
}
