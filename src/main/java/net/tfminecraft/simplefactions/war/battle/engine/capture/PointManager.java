package net.tfminecraft.simplefactions.war.battle.engine.capture;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;

import net.tfminecraft.vehicleframework.VehicleFramework;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.capture.CapturePoint;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.engine.win.FieldControlService;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.LiveText;

public class PointManager {
	private Battle b;
	private final CapturePointMarkerService markers = new CapturePointMarkerService();
	private final Map<String, LiveText> live = new HashMap<>();
	public List<CapturePoint> points = new ArrayList<CapturePoint>();
	public List<CapturePoint> getPoints() {
		return points;
	}
	public void setPoints(List<CapturePoint> points) {
		List<CapturePoint> snapshot = points.stream().map(CapturePoint::new).toList();
		this.points.clear();
		live.clear();
		this.points.addAll(snapshot);
	}
	public PointManager(Battle b) {
		this.b = b;
	}
	public void tick() {
		for(Player p : b.getPlayers()) {
			if(VehicleFramework.getVehicleManager().get(p) != null) {
				Scoreboard board = p.getScoreboard();
				Objective obj = board.getObjective("pointDummy");
				if(obj != null) obj.unregister();
				continue;
			}
			scoreboard(p);
		}
		for(CapturePoint p : points) {
			p.updateNearbyEntities();
			if (!b.isSequentialCapture() || CapturePoint.isFrontPoint(p, points, b)) {
				p.updateSides(b.getSides());
			}
			subtitle(p);
		}
		markers.tick(b, this);
	}
	// Entries are scoreboard names, which are strings with section codes.
	@SuppressWarnings({"deprecation"})
	private void scoreboard(Player p) {
		ScoreboardManager manager = Bukkit.getScoreboardManager();
		Scoreboard board = manager.getNewScoreboard();
		
		Objective obj = board.registerNewObjective("pointDummy", Criteria.DUMMY,
				live("title").component(Reply.of("battle.sidebar.title")));
		obj.setDisplaySlot(DisplaySlot.SIDEBAR);
		int i = 0;
		for(CapturePoint point : points) {
			boolean friendly = isOnSide(point.getController(), p);
			String message = live("list " + friendly + point.getId()).legacy(
					Reply.of(friendly ? "battle.sidebar.point-friendly" : "battle.sidebar.point-enemy",
							"point", point.getId(), "progress", point.getCaptureProgress()));
			Score s = obj.getScore(message);
			s.setScore(i);
			i++;
		}
		Score scoreDivider = obj.getScore(live("divider").legacy(Reply.of("battle.sidebar.divider")));
		scoreDivider.setScore(i);
		BattleSide viewer = b.getSideByPlayer(p);
		List<Reply> control = FieldControlService.scoreboardLines(b, viewer);
		for (int line = control.size() - 1; line >= 0; line--) {
			i++;
			String text = live("control " + line + (viewer == null ? "" : viewer.getId())).legacy(control.get(line));
			obj.getScore(text).setScore(i);
		}
		p.setScoreboard(board);
	}

	/** One text per place it is shown in, because the lists are drawn anew for every player five times a second. */
	private LiveText live(String place) {
		return live.computeIfAbsent(place, key -> new LiveText());
	}
	
	public boolean isOnSide(BattleSide s, Player p) {
		for(Warband w : s.getBands()) {
			for(Player wp : w.getPlayers()) {
				if(wp.equals(p)) return true;
			}
		}
		return false;
	}
	public void end(List<Player> list) {
		markers.reset();
		ScoreboardManager manager = Bukkit.getScoreboardManager();
		for (Player p : list) {
			if (p == null) {
				continue;
			}
			Scoreboard board = p.getScoreboard();
			Objective obj = board.getObjective("pointDummy");
			if (obj != null) {
				obj.unregister();
			}
			if (manager != null) {
				p.setScoreboard(manager.getMainScoreboard());
			}
		}
	}
	public void subtitle(CapturePoint p) {
		for(Entity en : p.getNearbyEntities()) {
			if(en instanceof Player) {
				Player player = (Player) en;
				boolean friendly = isOnSide(p.getController(), player);
				Texts.subtitle(player, live("subtitle " + friendly + p.getId()).component(
						Reply.of(friendly ? "battle.live.point-friendly" : "battle.live.point-enemy",
								"point", p.getId(), "progress", p.getCaptureProgress())), 20);
			}
		}
	}
}
