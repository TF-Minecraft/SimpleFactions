package net.tfminecraft.simplefactions.war.notice;

import static org.mockito.ArgumentMatchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.testsupport.Said;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.database.JsonUtil;

class WarNoticesTest {
	private static final String OFFLINE = "0a1b2c3d-offline";
	private static final String ONLINE = "0a1b2c3d-online";

	@TempDir
	Path data;

	private SimpleFactions previousPlugin;
	private int previousKeepDays;
	private Logger logger;
	private Player player;
	private MockedStatic<Bukkit> bukkit;

	@BeforeEach
	void setUp() {
		previousPlugin = SimpleFactions.plugin;
		previousKeepDays = Cache.warNoticeKeepDays;
		Cache.warNoticeKeepDays = 14;
		SimpleFactions plugin = mock(SimpleFactions.class);
		logger = mock(Logger.class);
		when(plugin.getDataFolder()).thenReturn(data.toFile());
		when(plugin.getLogger()).thenReturn(logger);
		SimpleFactions.plugin = plugin;
		player = mock(Player.class);
		when(player.getName()).thenReturn(OFFLINE);
		bukkit = mockStatic(Bukkit.class);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
		WarNotices.remover = File::delete;
		SimpleFactions.plugin = previousPlugin;
		Cache.warNoticeKeepDays = previousKeepDays;
	}

	private File inbox(String key) {
		return data.resolve("Notices").resolve(key + ".json").toFile();
	}

	@Test
	void anOnlineCharacterIsToldAtOnceAndNothingIsStored() {
		Player online = mock(Player.class);
		bukkit.when(() -> Bukkit.getPlayerExact(ONLINE)).thenReturn(online);

		WarNotices.send(ONLINE, Reply.finished("§cWar!"));

		Said.told(online, "War!");
		assertFalse(inbox(ONLINE).exists());
	}

	@Test
	void anOfflineCharacterReadsEveryNoticeAtItsNextSessionOnce() {
		WarNotices.send(OFFLINE, Reply.finished("first"));
		WarNotices.send(OFFLINE, Reply.finished("second"));
		assertTrue(inbox(OFFLINE).isFile());

		WarNotices.deliver(player);

		assertEquals(List.of("War news while you were away:"), Said.all(player));
		InOrder order = inOrder(player);
		order.verify(player).sendMessage(contains("first"));
		order.verify(player).sendMessage(contains("second"));
		assertFalse(inbox(OFFLINE).exists());

		WarNotices.deliver(player);
		verify(player).sendMessage(contains("first"));
		Said.total(1, player);
	}

	@Test
	void staleAndBrokenNoticesAreDroppedUnread() throws Exception {
		WarNotices.Inbox stored = new WarNotices.Inbox();
		WarNotices.Notice old = new WarNotices.Notice();
		old.at = System.currentTimeMillis() - 15 * 86_400_000L;
		old.text = "old";
		WarNotices.Notice blank = new WarNotices.Notice();
		blank.at = System.currentTimeMillis();
		stored.notices.add(old);
		stored.notices.add(null);
		stored.notices.add(blank);
		Files.createDirectories(inbox(OFFLINE).toPath().getParent());
		JsonUtil.writeJson(inbox(OFFLINE), stored);

		WarNotices.deliver(player);

		verify(player, never()).sendMessage(anyString());
		Said.nothing(player);
		assertFalse(inbox(OFFLINE).exists());
	}

	@Test
	void sendingDropsNoticesTooOldToBeShown() throws Exception {
		WarNotices.Inbox stored = new WarNotices.Inbox();
		WarNotices.Notice old = new WarNotices.Notice();
		old.at = System.currentTimeMillis() - 15 * 86_400_000L;
		old.text = "old";
		stored.notices.add(old);
		Files.createDirectories(inbox(OFFLINE).toPath().getParent());
		JsonUtil.writeJson(inbox(OFFLINE), stored);

		WarNotices.send(OFFLINE, Reply.finished("fresh"));

		WarNotices.Inbox kept = JsonUtil.readJson(inbox(OFFLINE), WarNotices.Inbox.class);
		assertEquals(1, kept.notices.size());
		assertEquals("fresh", Said.plain(kept.notices.get(0).text));
	}

	@Test
	void anUnreadableInboxIsLoggedAndReplaced() throws Exception {
		Files.createDirectories(inbox(OFFLINE).toPath().getParent());
		Files.writeString(inbox(OFFLINE).toPath(), "{ not json");

		WarNotices.send(OFFLINE, Reply.finished("fresh"));

		verify(logger).log(eq(Level.WARNING), startsWith("Could not read war notices"), any(Exception.class));
		WarNotices.deliver(player);
		verify(player).sendMessage(contains("fresh"));
	}

	@Test
	void anEmptyInboxFileReadsAsNoNotices() throws Exception {
		Files.createDirectories(inbox(OFFLINE).toPath().getParent());
		Files.writeString(inbox(OFFLINE).toPath(), "");

		WarNotices.deliver(player);

		verify(player, never()).sendMessage(anyString());
		Said.nothing(player);
		Files.writeString(inbox(OFFLINE).toPath(), "{\"notices\": null}");
		WarNotices.send(OFFLINE, Reply.finished("kept"));
		WarNotices.deliver(player);
		verify(player).sendMessage(contains("kept"));
	}

	@Test
	void aNoticeThatCannotBeSavedIsLogged() throws Exception {
		Files.writeString(data.resolve("Notices"), "a file where the folder should be");

		WarNotices.send(OFFLINE, Reply.finished("lost"));

		verify(logger).log(eq(Level.WARNING), startsWith("Could not save war notices"), any(Exception.class));
	}

	@Test
	void anInboxThatCannotBeRemovedIsLoggedButStillShown() {
		WarNotices.send(OFFLINE, Reply.finished("shown"));
		WarNotices.remover = file -> false;

		WarNotices.deliver(player);

		verify(logger).log(Level.WARNING, "Could not clear war notices " + OFFLINE + ".json", (Throwable) null);
		verify(player).sendMessage(contains("shown"));
	}

	@Test
	void unsafeKeysMissingInputsAndAMissingPluginStoreNothing() {
		WarNotices.send(null, Reply.finished("text"));
		WarNotices.send(OFFLINE, null);
		WarNotices.send("../escape", Reply.finished("text"));
		WarNotices.send("Upper", Reply.finished("text"));
		WarNotices.deliver(null);
		assertFalse(data.resolve("Notices").toFile().exists());
		assertNull(WarNotices.file(null));
		assertNull(WarNotices.file("x".repeat(65)));
		assertEquals(inbox(OFFLINE), WarNotices.file(OFFLINE));

		SimpleFactions.plugin = null;
		assertNull(WarNotices.file(OFFLINE));
		WarNotices.send(OFFLINE, Reply.finished("text"));
		WarNotices.deliver(player);
		verifyNoInteractions(logger);

		SimpleFactions.plugin = mock(SimpleFactions.class);
		assertNull(WarNotices.file(OFFLINE), "A plugin without a data folder stores nothing");
	}

	@Test
	void aNoticeWithABlankWordingIsNotKept() {
		WarNotices.send(OFFLINE, Reply.finished(" "));
		assertFalse(inbox(OFFLINE).exists());
	}

	@Test
	void noticesSavedBeforeMessagesYmlAreShownAsTheyWere() throws Exception {
		Files.createDirectories(inbox(OFFLINE).toPath().getParent());
		Files.writeString(inbox(OFFLINE).toPath(), "{\"notices\":[{\"at\":" + System.currentTimeMillis()
				+ ",\"text\":\"§6⚔ Fri 20/11 §eis a battle day in <b>§x§f§f§0§0§0§0Brume§e.\"}]}");

		WarNotices.deliver(player);

		verify(player).sendMessage("§6⚔ Fri 20/11 §eis a battle day in <b>§x§f§f§0§0§0§0Brume§e.");
	}

	@Test
	void noticesAreStoredAsFinishedTextTheOldVersionCanShow() throws Exception {
		WarNotices.send(OFFLINE, Reply.of("war.news.declared", "attacker", Texts.name("§x§f§f§0§0§0§0Brume"),
				"defender", "<red>Varn", "war", "Brume vs. Varn"));

		String saved = Files.readString(inbox(OFFLINE).toPath());
		assertTrue(saved.matches("(?s)\\{\\s*\"notices\": ?\\[\\s*\\{\\s*\"at\": ?\\d+,\\s*\"text\": ?\"[^\"]*\"\\s*}\\s*]\\s*}\\s*"), saved);
		String text = JsonUtil.readJson(inbox(OFFLINE), WarNotices.Inbox.class).notices.get(0).text;
		assertEquals("Brume declared war on <red>Varn: Brume vs. Varn.", Said.plain(text));
		assertTrue(text.contains("§x§f§f§0§0§0§0Brume"), text);
	}
}
