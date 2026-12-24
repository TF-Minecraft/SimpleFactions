package net.tfminecraft.simplefactions.testsupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.tlibs.feedback.MessageType;
import net.tfminecraft.tlibs.feedback.SentMessages;

/**
 * What was sent through {@code messages.yml} in this test, as plain text. It never reaches the mocked player, so
 * {@code verify(player, never()).sendMessage(...)} and {@code verifyNoInteractions(player)} say nothing about it: use
 * {@link #nothing}.
 */
public final class Said implements BeforeEachCallback, AfterEachCallback {
	private static final Pattern PLACEHOLDER = Pattern.compile("\\{[a-z-]+}");
	private static final Pattern CODE = Pattern.compile("§.");
	private static final Set<MessageType> REFUSALS = Set.of(MessageType.ERROR, MessageType.DENIED);
	private static final TextColor ERROR = TextColor.color(0xE8706A);
	private static SentMessages sent;

	@Override
	public void beforeEach(ExtensionContext context) {
		sent = SentMessages.record();
	}

	/** Also fails a test that left a placeholder empty. */
	@Override
	public void afterEach(ExtensionContext context) {
		List<SentMessages.Sent> all = sent.all();
		sent.close();
		for (SentMessages.Sent one : all) {
			assertFalse(PLACEHOLDER.matcher(one.message().plain()).find(), one.toString());
		}
	}

	public static List<Message> messages(CommandSender to) {
		return sent.all().stream().filter(one -> one.to() == to).map(SentMessages.Sent::message).toList();
	}

	public static List<String> all(CommandSender to) {
		return messages(to).stream().map(Message::plain).toList();
	}

	/** Exactly this text, once. */
	public static void told(CommandSender to, String text) {
		times(1, to, text);
	}

	/** Exactly this text, once, as a refusal. */
	public static void refused(CommandSender to, String text) {
		told(to, text);
		assertTrue(refuses(first(to, text)), () -> text + " is " + first(to, text).type());
	}

	/** Exactly this text, once, as something that worked. */
	public static void worked(CommandSender to, String text) {
		told(to, text);
		assertEquals(MessageType.SUCCESS, first(to, text).type(), text);
	}

	private static Message first(CommandSender to, String text) {
		return messages(to).stream().filter(one -> one.plain().equals(plain(text))).findFirst().orElseThrow();
	}

	/** Staff messages have one type, so a refusal among them is told by its red words. */
	public static boolean refuses(Message message) {
		return REFUSALS.contains(message.type())
				|| message.type() == MessageType.STAFF && holds(message.component(), ERROR);
	}

	private static boolean holds(Component text, TextColor colour) {
		return colour.equals(text.color()) || text.children().stream().anyMatch(child -> holds(child, colour));
	}

	/** This text, once. */
	public static void told(CommandSender to, Reply reply) {
		times(1, to, reply);
	}

	public static void times(int times, CommandSender to, Reply reply) {
		times(times, to, text(reply));
	}

	public static void times(int times, CommandSender to, String text) {
		assertEquals(times, all(to).stream().filter(plain(text)::equals).count(),
				() -> '"' + plain(text) + "\" in " + all(to));
	}

	public static void never(CommandSender to, Reply reply) {
		times(0, to, reply);
	}

	/** One message that holds this. */
	public static void part(CommandSender to, String fragment) {
		parts(1, to, fragment);
	}

	public static void parts(int times, CommandSender to, String fragment) {
		assertEquals(times, all(to).stream().filter(text -> text.contains(plain(fragment))).count(),
				() -> '"' + plain(fragment) + "\" in " + all(to));
	}

	public static void nothing(CommandSender to) {
		assertEquals(List.of(), all(to));
	}

	/** Anything at all, through {@code messages.yml} or sent to the mock by code that does not use it yet. */
	public static void something(CommandSender to) {
		if (all(to).isEmpty()) verify(to, atLeastOnce()).sendMessage(anyString());
	}

	/** How many messages there were. */
	public static void total(int times, CommandSender to) {
		assertEquals(times, all(to).size(), () -> all(to).toString());
	}

	/** This many refusals, whatever they say. */
	public static void refusals(int times, CommandSender to) {
		assertEquals(times, messages(to).stream().filter(Said::refuses).count(), () -> all(to).toString());
	}

	public static void clear() {
		sent.clear();
	}

	/** Exactly this text, as a refusal. */
	public static void refusal(String text, Reply reply) {
		assertEquals(plain(text), text(reply));
		assertTrue(refuses(reply.message()), () -> text + " is " + reply.message().type());
	}

	/** Exactly this text, as something that worked. */
	public static void success(String text, Reply reply) {
		assertEquals(plain(text), text(reply));
		assertEquals(MessageType.SUCCESS, reply.message().type(), text);
	}

	/** The commands the clickable parts of a text run, in order. Fails for a click that does something else. */
	public static List<String> commands(Component text) {
		ClickEvent click = text.clickEvent();
		if (click != null) assertEquals(ClickEvent.Action.RUN_COMMAND, click.action(), click.value());
		Stream<String> own = click == null ? Stream.empty() : Stream.of(click.value());
		return Stream.concat(own, text.children().stream().flatMap(child -> commands(child).stream())).toList();
	}

	/** Whether a reply is a refusal. */
	public static boolean refuses(Reply reply) {
		return refuses(reply.message());
	}

	/** The words of a reply; null when there is none. */
	public static String text(Reply reply) {
		return reply == null ? null : reply.message().plain();
	}

	/** Matches a reply that holds this, as an argument of a mocked call. */
	public static Reply holding(String fragment) {
		return argThat(reply -> reply != null && text(reply).contains(plain(fragment)));
	}

	/** Matches a reply with exactly this text, as an argument of a mocked call. */
	public static Reply saying(String text) {
		return argThat(reply -> reply != null && text(reply).equals(plain(text)));
	}

	public static List<String> texts(List<Reply> replies) {
		return replies.stream().map(Said::text).toList();
	}

	public static String plain(Component text) {
		return PlainTextComponentSerializer.plainText().serialize(text);
	}

	/** Without colour codes, such as those in a faction's name. */
	public static String plain(String text) {
		return CODE.matcher(text).replaceAll("");
	}

	/** A title with its subtitle and the timing in ticks, on a mocked player. */
	public static void title(Player to, String title, String subtitle, int in, int stay, int out) {
		Title.Times times = Title.Times.times(Duration.ofMillis(in * 50L), Duration.ofMillis(stay * 50L),
				Duration.ofMillis(out * 50L));
		verify(to).showTitle(argThat((Title shown) -> times.equals(shown.times())
				&& plain(shown.title()).equals(plain(title)) && plain(shown.subtitle()).equals(plain(subtitle))));
	}
}
