package com.bencodez.votingplugin.commands.tabcompleter;

import com.bencodez.votingplugin.VotingPluginMain;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandSendEvent;

import java.util.*;

/**
 * Filters VotingPlugin commands from the client command list (tab completion)
 * when they are disabled.
 * <p>
 * Hides the alias commands declared in VotingPlugin's plugin.yml ("votehelp",
 * "vhelp", "adminvotereload", ...) when they were loaded disabled (alias loading
 * or the vote command disabled). The state captured when the aliases were wired
 * at startup is used, not the live config, so after /av reload the client list
 * matches what actually works. A vote command label that VotingPlugin removed on
 * reload (rename/disable) is hidden only while it does not belong to another
 * plugin.
 * <p>
 * Commands of other plugins (including another plugin's /vote) are never
 * hidden.
 */
public class AliasCommandFilterListener implements Listener {

	private final VotingPluginMain plugin;

	private final String namespace;

	/**
	 * Lowercase alias command names (plugin.yml commands + their aliases) belonging
	 * to /vote.
	 */
	private final Set<String> voteAliases;

	/**
	 * Lowercase alias command names (plugin.yml commands + their aliases) belonging
	 * to /adminvote.
	 */
	private final Set<String> adminVoteAliases;

	/**
	 * Creates a new listener and caches aliases from VotingPlugin's plugin.yml.
	 *
	 * @param plugin VotingPlugin main instance
	 */
	public AliasCommandFilterListener(VotingPluginMain plugin) {
		this.plugin = plugin;
		this.namespace = plugin.getName().toLowerCase(Locale.ROOT) + ":";
		this.voteAliases = new HashSet<>();
		this.adminVoteAliases = new HashSet<>();
		buildAliasesToHide(plugin);
	}

	/**
	 * Removes disabled VotingPlugin commands from the player's available command
	 * list.
	 *
	 * @param event Bukkit command send event
	 */
	@EventHandler
	public void onPlayerCommandSend(PlayerCommandSendEvent event) {
		CommandMap commandMap = plugin.getServerCommandMap();
		event.getCommands().removeIf(cmd -> shouldHideCommand(cmd, commandMap));
	}

	/**
	 * Determines whether a specific command should be hidden.
	 *
	 * @param cmd        Command name (without '/'), possibly namespaced (e.g.
	 *                   "otherplugin:vote")
	 * @param commandMap server command map (may be null)
	 * @return true if the command should be hidden
	 */
	private boolean shouldHideCommand(String cmd, CommandMap commandMap) {
		String name = cmd.toLowerCase(Locale.ROOT);
		String base = name;

		if (name.contains(":")) {
			if (!name.startsWith(namespace)) {
				// Never touch other plugins' namespaced commands
				return false;
			}
			base = name.substring(namespace.length());
		}

		if (base.equals("adminvote") || base.equals("av")) {
			return false;
		}

		if (voteAliases.contains(base) || adminVoteAliases.contains(base)) {
			// State of the aliases as wired at startup (what actually works), not the
			// live config. A plain label may belong to another plugin (e.g. its own
			// /voteparty), only hide it while it resolves to VotingPlugin's command.
			if (plugin.getCommandLoader() == null || plugin.getCommandLoader().isAliasesEnabled()) {
				return false;
			}
			return name.startsWith(namespace) || isOwnCommand(commandMap, name);
		}

		if (plugin.isUnregisteredVoteLabel(name)) {
			// Hide a vote label we removed on reload, but only if no other plugin owns it now
			Command current = commandMap != null ? commandMap.getCommand(name) : null;
			return current == null || isOwnCommand(commandMap, name);
		}

		return false;
	}

	/**
	 * Whether the label currently resolves to a command of VotingPlugin.
	 *
	 * @param commandMap server command map (may be null)
	 * @param label      command label
	 * @return true if the command belongs to VotingPlugin
	 */
	private boolean isOwnCommand(CommandMap commandMap, String label) {
		Command current = commandMap != null ? commandMap.getCommand(label) : null;
		return current instanceof PluginIdentifiableCommand
				&& ((PluginIdentifiableCommand) current).getPlugin() == plugin;
	}

	/**
	 * Builds the sets of aliases to hide from VotingPlugin's plugin.yml.
	 * <p>
	 * Bukkit exposes the plugin.yml "commands" section via
	 * {@code plugin.getDescription().getCommands()}. Each command entry is a map
	 * that may contain an "aliases" key.
	 *
	 * @param plugin VotingPlugin main instance
	 */
	private void buildAliasesToHide(VotingPluginMain plugin) {
		Map<String, Map<String, Object>> commands = plugin.getDescription().getCommands();
		if (commands == null || commands.isEmpty()) {
			return;
		}

		for (Map.Entry<String, Map<String, Object>> entry : commands.entrySet()) {
			String commandName = entry.getKey().toLowerCase(Locale.ROOT);
			if (commandName.equals("adminvote") || commandName.equals("av")) {
				continue;
			}
			Set<String> out;
			if (commandName.startsWith("adminvote")) {
				out = adminVoteAliases;
			} else if (commandName.startsWith("vote")) {
				out = voteAliases;
			} else {
				continue;
			}
			out.add(commandName);
			addAliases(entry.getValue(), out);
		}
	}

	/**
	 * Adds the aliases of a plugin.yml command entry into the provided set.
	 *
	 * @param cmdInfo command entry from PluginDescriptionFile
	 * @param out     output set to add lowercase alias names into
	 */
	@SuppressWarnings("unchecked")
	private static void addAliases(Map<String, Object> cmdInfo, Set<String> out) {
		if (cmdInfo == null) {
			return;
		}

		Object aliasesObj = cmdInfo.get("aliases");
		if (aliasesObj instanceof String) {
			// plugin.yml also allows a single alias as a string
			out.add(((String) aliasesObj).toLowerCase(Locale.ROOT));
		} else if (aliasesObj instanceof Collection) {
			for (Object o : (Collection<Object>) aliasesObj) {
				if (o != null) {
					out.add(o.toString().toLowerCase(Locale.ROOT));
				}
			}
		}
	}
}
