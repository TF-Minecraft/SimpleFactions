package net.tfminecraft.simplefactions.objects.request;

import net.tfminecraft.simplefactions.diplomacy.RelationType;
import net.tfminecraft.simplefactions.guild.Guild;

public class RelationRequest extends Request{
	private final String targetFactionId;
	private RelationType type;
	private boolean trade;
	private boolean treaty;
	
	public RelationRequest(Guild sender, RelationType type, boolean trade) {
		this(sender, null, type, trade, false);
	}

	public RelationRequest(Guild sender, RelationType type, boolean trade, boolean treaty) {
		this(sender, null, type, trade, treaty);
	}

	public RelationRequest(Guild sender, String targetFactionId, RelationType type, boolean trade, boolean treaty) {
		super(sender);
		this.targetFactionId = targetFactionId;
		this.type = type;
		this.trade = trade;
		this.treaty = treaty;
	}

	public String getTargetFactionId() {
		return targetFactionId;
	}

	public RelationType getType() {
		return type;
	}

	public void setType(RelationType type) {
		this.type = type;
	}

	public boolean isTrade() {
		return trade;
	}

	public boolean isTreaty() {
		return treaty;
	}
}
