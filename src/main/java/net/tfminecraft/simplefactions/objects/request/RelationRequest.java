package net.tfminecraft.simplefactions.objects.request;

import net.tfminecraft.simplefactions.diplomacy.RelationType;
import net.tfminecraft.simplefactions.guild.Guild;

public class RelationRequest extends Request{
	private final String originFactionId;
	private final String targetFactionId;
	private final String senderKey;
	private RelationType type;
	private boolean trade;
	private boolean treaty;
	
	public RelationRequest(Guild sender, RelationType type, boolean trade) {
		this(sender, null, null, null, type, trade, false);
	}

	public RelationRequest(
			Guild sender,
			String originFactionId,
			String targetFactionId,
			String senderKey,
			RelationType type,
			boolean trade,
			boolean treaty) {
		super(sender);
		this.originFactionId = originFactionId;
		this.targetFactionId = targetFactionId;
		this.senderKey = senderKey;
		this.type = type;
		this.trade = trade;
		this.treaty = treaty;
	}

	public String getOriginFactionId() {
		return originFactionId;
	}

	public String getTargetFactionId() {
		return targetFactionId;
	}

	public String getSenderKey() {
		return senderKey;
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
