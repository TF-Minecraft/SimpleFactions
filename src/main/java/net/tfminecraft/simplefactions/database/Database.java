package net.tfminecraft.simplefactions.database;


import net.tfminecraft.simplefactions.identity.LeaderCharacters;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;

import net.tfminecraft.simplefactions.army.Military;
import net.tfminecraft.simplefactions.army.MilitaryExpansion;
import net.tfminecraft.simplefactions.army.Regiment;
import net.tfminecraft.simplefactions.loaders.RegimentLoader;
import net.tfminecraft.simplefactions.guild.branch.Branch;
import net.tfminecraft.simplefactions.guild.loans.Loan;
import net.tfminecraft.simplefactions.guild.upgrade.Upgrade;
import net.tfminecraft.simplefactions.guild.upgrade.UpgradeExpansion;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.income.LedgerHistory;
import net.tfminecraft.simplefactions.loaders.BranchLoader;
import net.tfminecraft.simplefactions.loaders.RankLoader;
import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.loaders.UpgradeLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.LogManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.objects.Bank;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.Modifier;
import net.tfminecraft.simplefactions.objects.PrestigeRank;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.core.WarMapper;
import net.tfminecraft.simplefactions.war.resolution.WarReparationsObligation;
import net.tfminecraft.simplefactions.enums.Stance;
import net.tfminecraft.simplefactions.government.StabilityModifier;
import net.tfminecraft.simplefactions.laws.Law;
import net.tfminecraft.simplefactions.laws.LawGroup;

public class Database {

	public int getTimer() {
		TimerData data = readTimerData();
		return data != null ? data.time : 0;
	}

	public int getDay() {
		TimerData data = readTimerData();
		return data != null ? data.day : 0;
	}

	/** Zero when no new day has been settled since new days followed the calendar. */
	public long getLastNewDay() {
		TimerData data = readTimerData();
		return data != null ? data.lastNewDay : 0;
	}

	private TimerData readTimerData() {
		try {
			File file = new File("plugins/SimpleFactions/Cache", "data.json");
			if (!file.exists()) return null;
			return JsonUtil.readJson(file, TimerData.class);
		} catch (Exception e) {
			e.printStackTrace();
			return null;
		}
	}

	public void saveTimer(int time, int day, long lastNewDay) {
		try {
			File folder = new File("plugins/SimpleFactions/Cache");
			if (!folder.exists()) folder.mkdirs();

			File file = new File(folder, "data.json");

			TimerData data = new TimerData();
			data.time = time;
			data.day = day;
			data.lastNewDay = lastNewDay;

			JsonUtil.writeJson(file, data);

		} catch (Exception e) {
			e.printStackTrace();
		}
	}

    /* =====================================================
     * FACTIONS
     * ===================================================== */

    public void loadFactions() {
        Bukkit.getLogger().info("[SimpleFactions] Loading factions (Gson)");

        File folder = new File("plugins/SimpleFactions/Data");
        if (!folder.exists()) folder.mkdirs();

        // Suppressed for the whole load: each faction and guild calls updateWealth, which
        // cascades into a full-server prestige pass over a partial list. FactionManager.run
        // recomputes once everything is in.
        File[] files = folder.listFiles();
        if (files == null) {
            throw new IllegalStateException("Cannot read faction directory: " + folder.getAbsolutePath());
        }
        boolean wasLoading = FactionManager.loading;
        FactionManager.loading = true;
        try {
            for (File file : files) {
                if (!file.getName().endsWith(".json")) continue;

                try {
                    FactionData data = JsonUtil.readJson(file, FactionData.class);
                    if (data == null || data.id == null) continue;

                    // --- Provinces ---
                    List<Integer> provinces = new ArrayList<>();
                    for (Number n : data.provinces) provinces.add(n.intValue());

                    // --- Titles ---
                    List<Title> titles = new ArrayList<>();
                    for (String tid : data.titles) {
                        Title t = TitleLoader.getById(tid);
                        if (t != null) titles.add(t);
                    }

                    int capital = data.capital != null ? data.capital : -1;
                    int extraCap = data.extraNodeCapacity != null ? data.extraNodeCapacity.intValue() : 0;

                    double citizenTax = data.citizenTax != null ? data.citizenTax : 5.0;
                    double guildTax = data.guildTax != null ? data.guildTax : 5.0;
                    double vassalTax = data.vassalTax != null ? data.vassalTax : 5.0;
                    double dividendTax = data.dividendTax != null ? data.dividendTax : 5.0;
                    double tariffs = data.tariffs != null ? data.tariffs : 5.0;
                
                    // Deep copy specific taxes
                    HashMap<String, HashMap<String, Double>> specificTaxes = new HashMap<>();
                    if (data.specificTaxes != null) {
                        for (HashMap.Entry<String, HashMap<String, Double>> entry : data.specificTaxes.entrySet()) {
                            if (entry.getValue() != null) {
                                specificTaxes.put(entry.getKey(), new HashMap<>(entry.getValue()));
                            }
                        }
                    }

                    Faction f = new Faction(
                            data.id,
                            data.rgb,
                            provinces,
                            titles,
                            data.leader,
                            data.name,
                            data.rulerTitle,
                            data.banner,
                            data.government,
                            data.culture,
                            data.religion,
                            extraCap,
                            loadModifiers(data.prestigeModifiers),
                            citizenTax,
                            guildTax,
                            vassalTax,
                            dividendTax,
                            tariffs,
                            specificTaxes,
                            capital,
                            data.laws,
                            data.governmentData
                    );
                    f.getVehicleFeeHandler().load(data.vehicleFees, data.vehicleTypeFees);
                    if (data.lawChangedAt != null) {
                        for (Map.Entry<String, Long> entry : data.lawChangedAt.entrySet()) {
                            LawGroup group = f.getLawHandler().getGroup(entry.getKey());
                            if (group != null && entry.getValue() != null) group.setChangedAt(entry.getValue());
                        }
                    }

                    // --- Rank / founding ---
                    // Rank is derived state that only climbs one level per updatePrestige, so it
                    // has to be restored rather than re-derived from a cold ladder on every boot.
                    if (data.rank != null) {
                        PrestigeRank restored = RankLoader.getByString(data.rank);
                        if (restored != null) f.setRank(restored);
                    }
                    f.setFoundedAt(data.foundedAt != null ? data.foundedAt : System.currentTimeMillis()/1000L);
                    f.setCapitalMoves(data.capitalMoves != null ? data.capitalMoves : 0);
                    f.setEspionage(data.espionage);
                    f.rememberLeaderCharacter(data.leaderCharacter, data.leaderCharacterOf);

                    if (data.settlements != null) {
                        f.getSettlementHandler().load(data.settlements);
                    }

                    if (data.installations != null) {
                        f.getInstallationHandler().load(data.installations);
                    }
                    if (data.installationQueue != null) {
                        f.getInstallationHandler().loadConstruction(data.installationQueue);
                    }

                    // --- Relations ---
                    if (data.relations == null) {
                        LogManager.relations("JSON %s relations=null", f.getId());
                    } else {
                        LogManager.relations("JSON %s relations=%s", f.getId(), data.relations);
                        for (String r : data.relations) {
                            FactionManager.addDBRelation(f, r);
                        }
                    }

                    if(data.tradeRelations != null) {
                        for (String r : data.tradeRelations) {
                            FactionManager.addDBTradeRelation(f, r);
                        }
                    }

                    if(data.treatyRelations != null) {
                        for (String r : data.treatyRelations) {
                            FactionManager.addDBTreatyRelation(f, r);
                        }
                    }
                    if (data.treatyNotices != null) {
                        data.treatyNotices.forEach((id, endsAt) -> {
                            if (id != null && endsAt != null) f.getDiplomacyHandler().setTreatyNoticeEnd(id, endsAt);
                        });
                    }

                    // --- Tier ---
                    if (data.tierIndex != null) {
                        f.getTier().setIndex(data.tierIndex.intValue());
                    }

                    // --- Military ---
                    Military m = f.getMilitary();
                    for (String s : data.military) {
                        String[] split = s.split("\\.");
                        Regiment r = m.getRegiment(split[0]);
                        if (r == null) continue;
                        r.setCurrentSlots(Integer.parseInt(split[1]));
                        // "id.current.free"; older "id.current" saves always had the regiments.yml default free.
                        Regiment prototype = RegimentLoader.getByString(split[0]);
                        r.setFreeSlots(split.length > 2 ? Integer.parseInt(split[2])
                                : prototype == null ? 0 : prototype.getFreeSlots());
                    }
                    // Laws are already applied; overlord grants are re-derived once relations load.
                    m.refreshLawSlots();

                    for (String s : data.militaryQueue) {
                        String[] split = s.split("\\.");
                        m.addQueueItem(m.getRegiment(split[0]), Integer.parseInt(split[1]));
                    }

                    // --- Guild ---
                    if (data.guilds != null) {
                        for (GuildData gd : data.guilds) {

                            if(gd.loans != null) {
                                for (LoanData ld : gd.loans) {
                                    FactionManager.addDBLoan(ld);
                                }
                            }

                            Guild g = new Guild(gd, f);
                            g.rememberLeaderCharacter(gd.leaderCharacter, gd.leaderCharacterOf);

                            // --- Bank ---
                            if ("true".equalsIgnoreCase(gd.bank)) {
                                Chunk c = Bukkit.getWorld(gd.world)
                                        .getChunkAt(gd.xPos.intValue(), gd.zPos.intValue());
                                g.setBank(new Bank(g, gd.balance != null ? gd.balance : 0.0, c));
                            } else if ("false".equalsIgnoreCase(gd.bank)) {
                                g.setBank(null);
                            }

                            // --- Upgrade Queue ---
                            if (gd.upgradeQueue != null) {
                                for (UpgradeExpansionData ued : gd.upgradeQueue) {
                                    Upgrade upgrade = g.getUpgrade(ued.upgrade);
                                    if (upgrade != null) {
                                        g.addQueuedUpgrade(upgrade, ued.timeLeft);
                                    }
                                }
                            }

                            f.getGuildHandler().addGuild(g);
                            // Restored upgrades and persistent modifiers count even without a saved bank.
                            g.updateWealth();
                        }
                    }

                    if (data.warReparationsObligations != null) {
                        for (WarReparationsObligationData obligationData : data.warReparationsObligations) {
                            if (obligationData == null
                                    || obligationData.payeeFactionId == null
                                    || obligationData.payeeFactionId.isBlank()) {
                                continue;
                            }
                            double percent = obligationData.incomePercent != null ? obligationData.incomePercent : 0.0;
                            int days = obligationData.daysRemaining != null ? obligationData.daysRemaining : 0;
                            if (percent <= 0 || days <= 0) {
                                continue;
                            }
                            f.addWarReparationsObligation(new WarReparationsObligation(
                                    obligationData.payeeFactionId, percent, days));
                        }
                    }

                    FactionManager.factions.add(f);
                    f.updateWealth();

                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        } finally {
            FactionManager.loading = wasLoading;
        }
    }

    /* =====================================================
     * SAVE
     * ===================================================== */

    public void saveFaction(Faction f) {
        saveFactionChecked(f);
    }

    /** Office mutations must not acknowledge success unless the faction save completed. */
    public boolean saveFactionChecked(Faction f) {
        return saveFaction(f, false, null);
    }

    /** Force the saved state to storage before marking an intent's effects complete. */
    public boolean saveFactionDurably(Faction f) {
        return saveFaction(f, true, null);
    }

    /** As {@link #saveFactionDurably(Faction)}, but the save is durable only after {@code batch.commit()}. */
    public boolean saveFactionDurably(Faction f, DurableJson.Batch batch) {
        return saveFaction(f, true, batch);
    }

    private boolean saveFaction(Faction f, boolean durable, DurableJson.Batch batch) {
        try {
            File file = new File("plugins/SimpleFactions/Data", f.getId() + ".json");

            FactionData data = new FactionData();
            data.id = f.getId();
            data.name = f.getName();
            data.rgb = f.getRGB();
            data.leader = f.getLeader();
            rememberLeaderCharacters(f);
            data.leaderCharacter = f.getLeaderCharacter();
            data.leaderCharacterOf = f.getLeaderCharacterOf();
            data.rulerTitle = f.getRulerTitle();
            data.government = f.getGovernmentString();
            data.culture = f.getCulture();
            data.religion = f.getReligion();

            data.citizenTax = f.getTaxHandler().getCitizenTax();
            data.guildTax = f.getTaxHandler().getGuildTax();
            data.vassalTax = f.getTaxHandler().getVassalTax();
            data.dividendTax = f.getTaxHandler().getDividendTax();
            data.tariffs = f.getTaxHandler().getTariffs();
            data.specificTaxes = serializeSpecificTaxes(f.getTaxHandler());
            data.vehicleFees = new HashMap<>(f.getVehicleFeeHandler().serializeRates());
            data.vehicleTypeFees = new HashMap<>();
            for (Map.Entry<String, Map<String, Double>> entry
                    : f.getVehicleFeeHandler().serializeTypeRates().entrySet()) {
                data.vehicleTypeFees.put(entry.getKey(), new HashMap<>(entry.getValue()));
            }
            data.capital = f.getCapital();
            data.extraNodeCapacity = (double) f.getExtraNodeCapacity();

            data.banner = new ArrayList<>(f.getBannerPatterns());
            
            // --- Government ---
            data.governmentData = f.getGovernment().serialize();

            data.settlements = f.getSettlementHandler().serialize();
            data.installations = f.getInstallationHandler().serialize();
            data.installationQueue = f.getInstallationHandler().serializeConstruction();

            for (int p : f.getProvinces()) data.provinces.add(p);
            for (Title t : f.getTitles()) data.titles.add(t.getId());

            // --- Military ---
            for (Regiment r : f.getMilitary().getRegiments()) {
                if (!r.isLevy()) {
                    data.military.add(r.getId() + "." + r.getCurrentSlots() + "." + r.getFreeSlots());
                }
            }

            for (MilitaryExpansion e : f.getMilitary().getQueue()) {
                data.militaryQueue.add(e.getRegiment().getId() + "." + e.getTimeLeft());
            }

            // --- Relations ---
            f.getRelations().forEach((id, rel) ->
                    data.relations.add(id + "(" + rel.getType().getId() + "."
                            + rel.getAttitude().getId() + "." + rel.getOpinion() + ")"));
            LogManager.relations("SAVE %s relations=%s", f.getId(), data.relations);
            // --- Trade Relations ---
            f.getDiplomacyHandler().getTradeRelations().forEach((id, rel) ->
                    data.tradeRelations.add(id + "(" + rel.getId() + ")"));
            f.getDiplomacyHandler().getTreatyRelations().forEach((id, rel) -> {
                if (rel != null && rel.isTreaty() && !rel.isClearTreaty()) {
                    data.treatyRelations.add(id + "(" + rel.getId() + ")");
                }
            });
            data.treatyNotices.putAll(f.getDiplomacyHandler().getTreatyNotices());

            // --- Modifiers ---
            f.getPrestigeModifiers().forEach(m -> {
                if(m.isPersistent())
                    data.prestigeModifiers.add(m.getType() + "(" + m.getAmount() + ")");
            });

            // --- Rank / founding ---
            data.rank = f.getRank() != null ? f.getRank().getId() : null;
            data.foundedAt = f.getFoundedAt();
            data.capitalMoves = f.getCapitalMoves();
            data.espionage = f.getEspionage();

            // --- Guild ---
            for (Guild g : f.getGuildHandler().getGuilds()) {

                GuildData gd = new GuildData();
                gd.id = g.getId();
                gd.incarnation = g.getIncarnation();
                gd.name = g.getOwnName();
                gd.leader = g.getLeader();
                gd.leaderCharacter = g.getLeaderCharacter();
                gd.leaderCharacterOf = g.getLeaderCharacterOf();
                if (g.isLeaderless() || g.isHeld()) {
                    gd.deadLeader = g.getDeadLeader();
                    gd.leaderlessSince = g.getLeaderlessSince();
                    gd.emptySince = g.getEmptySince();
                    if (g.getClosingSince() > 0) gd.closingSince = g.getClosingSince();
                    gd.leaderOffer = g.getLeaderOffer();
                }
                gd.rgb = g.getRGB();
                gd.type = g.getType().getId();
                gd.capital = g.getCapital();
                gd.members = new ArrayList<>(g.getMembers());
                gd.banner = new ArrayList<>(g.getBannerPatterns());
                gd.stance = g.isBase() ? g.getFaction().getOverlord() != null ? 
                            g.getStance(g.getFaction().getOverlord()).name() : 
                            g.getStance(g.getFaction()).name() : 
                            g.getStance(g.getFaction()).name();
                gd.creditScore = g.getLoanHandler().getCreditScore();
                gd.usedLoanOffers = g.getLoanHandler().getUsedOffers();
                gd.repressed = g.isRepressed();
                gd.favoured = g.isFavoured();
                gd.dividendPercent = g.getDividendPercent();
                gd.donation = g.getDonationAmount();
                gd.dividendEligible = g.getDividendEligibleSnapshot();
                gd.casinoProfit = g.getLedger().getCasinoProfit();
                gd.casinoProfitOperations = g.getLedger().getCasinoProfitOperations();
                gd.vehicleFeeIncome = g.getLedger().getVehicleFeeIncome();
                Map<String, Double> citizenTaxes = g.getLedger().getCitizenTaxesCopy();
                gd.citizenTaxes = citizenTaxes.isEmpty() ? null : citizenTaxes;
                LedgerHistory history = g.getLedger().getHistory();
                Map<String, Map<String, Double>> lastDay = history.getLastDayCopy();
                gd.ledgerLastDay = lastDay.isEmpty() ? null : lastDay;
                Map<String, Map<String, Double>> lifetime = history.getLifetimeCopy();
                gd.ledgerLifetime = lifetime.isEmpty() ? null : lifetime;
                Map<String, Double> depositsToday = history.getDepositsTodayCopy();
                gd.depositsToday = depositsToday.isEmpty() ? null : depositsToday;
                gd.company = g.getCompany() != null ? g.getCompany().serialize() : null;

                // --- Bank ---
                if (g.getBank() != null) {
                    Bank b = g.getBank();
                    gd.bank = "true";
                    gd.world = b.getChunk().getWorld().getName();
                    gd.xPos = (double) b.getChunk().getX();
                    gd.zPos = (double) b.getChunk().getZ();
                    gd.balance = b.getWealth();
                } else {
                    gd.bank = "false";
                }
                // --- Modifiers ---
				g.getWealthModifiers().forEach(m -> {
                    if(m.isPersistent())
                        gd.wealthModifiers.add(m.getType() + "(" + m.getAmount() + ")");
                });

                gd.pillageHits = new ArrayList<>();
                if (g.getPillageHits() != null) {
                    for (StabilityModifier modifier : g.getPillageHits()) {
                        if (modifier == null) {
                            continue;
                        }
                        StabilityModifierData modifierData = new StabilityModifierData();
                        modifierData.name = modifier.getName();
                        modifierData.modifier = modifier.getModifier();
                        modifierData.decay = modifier.getDecay();
                        gd.pillageHits.add(modifierData);
                    }
                }

                for (Map.Entry<Integer, Branch> e : g.getBranches().entrySet()) {
                    Branch b = e.getValue();
                    GuildBranchData bd = new GuildBranchData();
                    bd.id = b.getId();
                    bd.level = b.getLevel();
                    gd.branches.add(bd);
                }

                for (Upgrade u : g.getUpgrades()) {
                    GuildBranchData bd = new GuildBranchData();
                    bd.id = u.getId();
                    bd.level = u.getLevel();
                    gd.upgrades.add(bd);
                }

                for (UpgradeExpansion e : g.getUpgradeQueue()) {
                    UpgradeExpansionData ued = new UpgradeExpansionData();
                    ued.upgrade = e.getUpgrade().getId();
                    ued.timeLeft = e.getTimeLeft();
                    gd.upgradeQueue.add(ued);
                }

                for(Loan loan : g.getLoanHandler().getLoansGiven()) {
                    gd.loans.add(new LoanData(loan));
                }

                data.guilds.add(gd);
            }


            // --- Laws ---
            for (LawGroup group : f.getLawHandler().getGroupList()) {
                Law current = group.getCurrent();
                if (current != null) {
                    data.laws.add(group.getId() + ":" + current.getId());
                }
                if (group.getChangedAt() > 0) {
                    data.lawChangedAt.put(group.getId(), group.getChangedAt());
                }
            }

            data.overlord = RelationManager.getOverlord(f);
            data.tierIndex = (double) f.getTier().getIndex();

            data.warReparationsObligations = new ArrayList<>();
            for (WarReparationsObligation obligation : f.getWarReparationsObligations()) {
                if (obligation == null || !obligation.isActive()) {
                    continue;
                }
                WarReparationsObligationData obligationData = new WarReparationsObligationData();
                obligationData.payeeFactionId = obligation.getPayeeFactionId();
                obligationData.incomePercent = obligation.getIncomePercent();
                obligationData.daysRemaining = obligation.getDaysRemaining();
                data.warReparationsObligations.add(obligationData);
            }

            if (batch != null) batch.write(file.toPath(), data);
            else if (durable) DurableJson.write(file.toPath(), data);
            else JsonUtil.writeJsonAtomic(file, data);
            return true;

        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /* =====================================================
     * HELPERS
     * ===================================================== */

    /**
     * Brings the realm's and its guilds' leader characters up to date before
     * they are written. A name learned here must still reach the map: the join
     * refresh that runs later would find nothing new and leave nation.json
     * stale, so the map is told now.
     */
    static void rememberLeaderCharacters(Faction f) {
        boolean changed = LeaderCharacters.refresh(f);
        for (Guild g : f.getGuildHandler().getGuilds()) {
            if (g != null) changed |= LeaderCharacters.refresh(g);
        }
        if (changed && FactionManager.getMap() != null) {
            FactionManager.getMap().markLeaderNamesChanged();
        }
    }

    public static List<Modifier> loadModifiers(List<String> raw) {
        List<Modifier> list = new ArrayList<>();
        for (String s : raw) {
            String type = s.substring(0, s.indexOf("("));
            double amt = Double.parseDouble(s.substring(s.indexOf("(") + 1, s.indexOf(")")));
            list.add(new Modifier(type, amt, true));
        }
        return list;
    }

    private HashMap<String, HashMap<String, Double>> serializeSpecificTaxes(net.tfminecraft.simplefactions.objects.handler.TaxHandler taxHandler) {
        HashMap<String, HashMap<String, Double>> result = new HashMap<>();
        
        HashMap<net.tfminecraft.simplefactions.government.proposal.TaxTarget, HashMap<String, Double>> specificTaxes = taxHandler.getSpecificTaxes();
        for (Map.Entry<net.tfminecraft.simplefactions.government.proposal.TaxTarget, HashMap<String, Double>> entry : specificTaxes.entrySet()) {
            result.put(entry.getKey().name(), new HashMap<>(entry.getValue()));
        }
        
        return result;
    }

    public void deleteFaction(Faction f) {
        File file = new File("plugins/SimpleFactions/Data", f.getId() + ".json");
        if (file.exists()) file.delete();
    }

	public void saveWar(War war) {
		try {
			File folder = new File("plugins/SimpleFactions/Wars");
			if (!folder.exists()) folder.mkdirs();

			File file = new File(folder, "war_" + war.getId() + ".json");
			WarData data = WarMapper.toData(war);
			JsonUtil.writeJson(file, data);

		} catch (Exception e) {
			e.printStackTrace();
		}
	}

	public List<War> loadWars() {
		List<War> wars = new ArrayList<>();
		File folder = new File("plugins/SimpleFactions/Wars");

		if (!folder.exists() || !folder.isDirectory()) return wars;

		File[] files = folder.listFiles();
		if (files == null) return wars;

		for (File file : files) {
			if (!file.getName().endsWith(".json")) continue;

			WarData data;
			War war;
			try {
				data = JsonUtil.readJson(file, WarData.class);
				if (data == null) continue;
				war = WarMapper.fromData(data);
			} catch (Exception e) {
				e.printStackTrace();
				continue;
			}
			if (war == null) {
				java.util.logging.Logger.getLogger(Database.class.getName()).warning(
						"Cannot restore war from " + file + "; keeping its file for recovery");
				continue;
			}
			if (data.installationReferenceVersion < 1) {
				net.tfminecraft.simplefactions.installation.WarInstallationMigration.migrate(war);
				try {
					JsonUtil.writeJsonAtomic(file, WarMapper.toData(war));
				} catch (java.io.IOException e) {
					throw new IllegalStateException("Cannot save migrated war " + war.getId(), e);
				}
			}
			wars.add(war);
		}

		return wars;
	}

	public void deleteWar(War war) {
		File file = new File("plugins/SimpleFactions/Wars", "war_" + war.getId() + ".json");
		if (file.exists()) file.delete();
	}

	public void saveBattle(net.tfminecraft.simplefactions.war.battle.engine.core.Battle battle) {
		if (battle == null) {
			return;
		}
		try {
			File folder = new File("plugins/SimpleFactions/Battles");
			if (!folder.exists()) {
				folder.mkdirs();
			}
			File file = new File(folder, "battle_" + battle.getId() + ".json");
			net.tfminecraft.simplefactions.database.BattleData data =
					net.tfminecraft.simplefactions.war.battle.persistence.BattleMapper.toData(battle);
			java.nio.file.Path path = file.toPath();
			byte[] next = JsonUtil.GSON.toJson(data).getBytes(java.nio.charset.StandardCharsets.UTF_8);
			try {
				if (java.nio.file.Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)
						&& java.util.Arrays.equals(java.nio.file.Files.readAllBytes(path), next)) {
					return;
				}
			} catch (java.io.IOException ignored) {
				// Fall through to overwrite when the existing battle file cannot be read.
			}
			JsonUtil.writeJson(file, data);
		} catch (Exception e) {
			e.printStackTrace();
		}
	}

	public void saveWarband(net.tfminecraft.simplefactions.war.battle.warband.Warband warband) {
		if (warband == null) {
			return;
		}
		try {
			File folder = new File("plugins/SimpleFactions/Warbands");
			if (!folder.exists()) {
				folder.mkdirs();
			}
			File file = new File(folder, "warband_" + warband.getId() + ".json");
			net.tfminecraft.simplefactions.war.battle.persistence.WarbandCharacters.save(file, warband);
		} catch (Exception e) {
			e.printStackTrace();
		}
	}

	public void deleteBattleFile(String battleId) {
		if (battleId == null) {
			return;
		}
		File file = new File("plugins/SimpleFactions/Battles", "battle_" + battleId + ".json");
		if (file.exists()) {
			file.delete();
		}
	}

	public void deleteWarbandFile(String warbandId) {
		if (warbandId == null) {
			return;
		}
		File file = new File("plugins/SimpleFactions/Warbands", "warband_" + warbandId + ".json");
		if (net.tfminecraft.simplefactions.war.battle.persistence.WarbandCharacters.isHeld(file)) return;
		DurableJson.forgetPublished(file.toPath());
		if (file.exists()) {
			file.delete();
		}
	}

	public java.util.List<net.tfminecraft.simplefactions.war.battle.warband.Warband> loadWarbands() {
		java.util.List<net.tfminecraft.simplefactions.war.battle.warband.Warband> warbands = new ArrayList<>();
		File folder = new File("plugins/SimpleFactions/Warbands");
		if (!folder.exists() || !folder.isDirectory()) {
			return warbands;
		}
		File[] files = folder.listFiles();
		if (files == null) {
			return warbands;
		}
		for (File file : files) {
			if (!file.getName().endsWith(".json")) {
				continue;
			}
			try {
				net.tfminecraft.simplefactions.war.battle.warband.Warband warband =
						net.tfminecraft.simplefactions.war.battle.persistence.WarbandCharacters.read(file);
				if (warband != null) {
					warbands.add(warband);
				}
			} catch (Exception e) {
				e.printStackTrace();
			}
		}
		return warbands;
	}

	public java.util.List<net.tfminecraft.simplefactions.war.battle.engine.core.Battle> loadBattles() {
		java.util.List<net.tfminecraft.simplefactions.war.battle.engine.core.Battle> loaded = new ArrayList<>();
		File folder = new File("plugins/SimpleFactions/Battles");
		if (!folder.exists() || !folder.isDirectory()) {
			return loaded;
		}
		File[] files = folder.listFiles();
		if (files == null) {
			return loaded;
		}
		for (File file : files) {
			if (!file.getName().endsWith(".json")) {
				continue;
			}
			try {
				net.tfminecraft.simplefactions.database.BattleData data =
						JsonUtil.readJson(file, net.tfminecraft.simplefactions.database.BattleData.class);
				net.tfminecraft.simplefactions.war.battle.engine.core.Battle battle =
						net.tfminecraft.simplefactions.war.battle.persistence.BattleMapper.fromData(data);
				if (battle != null) {
					loaded.add(battle);
				}
			} catch (Exception e) {
				e.printStackTrace();
			}
		}
		return loaded;
	}
}
