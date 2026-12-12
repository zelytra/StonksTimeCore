package com.github.timepsilon.config;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

public class STCConfigServer {

    public static final STCConfigServer CONFIG;
    public static final ModConfigSpec CONFIG_SPEC;

    public final ModConfigSpec.IntValue BASE_TIME;
    public final ModConfigSpec.IntValue TIME_TO_MONEY; // mcoin/s
    public final ModConfigSpec.IntValue SAFE_TIME;
    public final ModConfigSpec.IntValue DANGER_TIME;
    public final ModConfigSpec.IntValue DT_FOR_GAIN_1HP;
    public final ModConfigSpec.IntValue DT_FOR_LOSE_1HP;
    public final ModConfigSpec.IntValue MAX_HP;
    public final ModConfigSpec.IntValue MIN_HP;
    public final ModConfigSpec.IntValue DEATH_CAP;
    public final ModConfigSpec.DoubleValue DEATH_LOSS;

    public final ModConfigSpec.DoubleValue SCT_GOLDEN_TICKET_PROBABILITY;
    public final ModConfigSpec.DoubleValue SCT_GOLDEN_TICKET_ADDITIONAL_PROBABILITY;
    public final ModConfigSpec.IntValue SCT_REDUCTION_CHARACTERISTIC_AMOUNT;
    public final ModConfigSpec.DoubleValue SCT_REDUCTION_LIMIT_PROPORTION;
    public final ModConfigSpec.IntValue SCT_REDUCTION_TIME;
    public final ModConfigSpec.DoubleValue RANDOMIUM_LOG_MEAN;
    public final ModConfigSpec.DoubleValue RANDOMIUM_LOG_ERROR;

    public final ModConfigSpec.IntValue MALUS_AVERAGE_TIME;
    public final ModConfigSpec.DoubleValue TIME_PLAYED_DEBT_TIME;
    public final ModConfigSpec.DoubleValue TIME_PLAYED_DEBT_COEFFICIENT;
    public final ModConfigSpec.DoubleValue BANKRUPT_DEBT_COEFFICIENT;
    public final ModConfigSpec.DoubleValue DEBT_INTEREST;
    public final ModConfigSpec.IntValue FREE_MONEY_GRACE;
    public final ModConfigSpec.IntValue DURATION_GRACE;
    public final ModConfigSpec.DoubleValue SELL_MALUS_GRACE;
    public final ModConfigSpec.IntValue BANKRUPTCY_AD_INTERVAL;
    public final ModConfigSpec.BooleanValue DEBT_COLLECTOR_ENABLED;
    public final ModConfigSpec.IntValue DEBT_COLLECTOR_COOLDOWN_BANKRUPT;
    public final ModConfigSpec.IntValue DEBT_COLLECTOR_PENALTY_BANKRUPT;
    public final ModConfigSpec.DoubleValue DEBT_COLLECTOR_NIGHT_CHANCE;
    public final ModConfigSpec.IntValue DEBT_COLLECTOR_NIGHT_DURATION_NOT_BANKRUPT;
    public final ModConfigSpec.DoubleValue DEBT_COLLECTOR_SPEED;
    public final ModConfigSpec.IntValue DEBT_COLLECTOR_PENALTY_NOT_BANKRUPT;

    public final ModConfigSpec.DoubleValue SRE_GAIN_AMOUNT;
    public final ModConfigSpec.DoubleValue SRE_GAIN_ERROR;
    public final ModConfigSpec.DoubleValue SRE_LOSS_AMOUNT;
    public final ModConfigSpec.DoubleValue SRE_LOSS_ERROR;
    public final ModConfigSpec.DoubleValue SRE_TP_DISTANCE;
    public final ModConfigSpec.DoubleValue SRE_TP_PROBABILITY;
    public final ModConfigSpec.IntValue SRE_LIFELINK_DURATION;
    public final ModConfigSpec.IntValue SRE_HOT_POTATO_DURATION;
    public final ModConfigSpec.DoubleValue SRE_SLOW_DOWN_FACTOR;
    public final ModConfigSpec.IntValue SRE_SLOW_DOWN_DURATION;
    public final ModConfigSpec.DoubleValue SRE_SPEED_UP_FACTOR;
    public final ModConfigSpec.IntValue SRE_SPEED_UP_DURATION;
    public final ModConfigSpec.IntValue SRE_LUCKY_SCT_DURATION;
    public final ModConfigSpec.IntValue SRE_TIMELESS_DURATION;
    public final ModConfigSpec.IntValue SRE_TIMELESS_LOSS;
    public final ModConfigSpec.IntValue SRE_GROWTH_SPURT_DURATION;
    public final ModConfigSpec.DoubleValue SRE_GROWTH_SPURT_FACTOR;
    public final ModConfigSpec.IntValue SRE_SHRINKFLATION_DURATION;
    public final ModConfigSpec.DoubleValue SRE_SHRINKFLATION_FACTOR;
    public final ModConfigSpec.IntValue SRE_MIRROR_DURATION;

    public final ModConfigSpec.BooleanValue ENABLE_SQL_STATS;
    public final ModConfigSpec.IntValue BANK_SAVE_INTERVAL_SECONDS;
    public final ModConfigSpec.IntValue GRAFANA_SNAPSHOT_INTERVAL_SECONDS;
    public final ModConfigSpec.IntValue MONEY_GRAPH_WINDOW_MINUTES;

    static {
        Pair<STCConfigServer,ModConfigSpec> pair = new ModConfigSpec.Builder().configure(STCConfigServer::new);
        CONFIG = pair.getLeft();
        CONFIG_SPEC = pair.getRight();
    }

    private STCConfigServer(ModConfigSpec.Builder builder) {
        builder.translation("config.stonkstimecore.timer").push("timer");
        BASE_TIME = builder
                .comment("The starting time that a new player starts at. (s)")
                .translation("config.stonkstimecore.baseTime")
                .defineInRange("baseTime", 4*60*60, 0, Integer.MAX_VALUE);
        TIME_TO_MONEY = builder
                .comment("Conversion factor to convert the player's time (s) to the player's money.")
                .translation("config.stonkstimecore.timeToMoney")
                .defineInRange("timeToMoney", 1, 1, Integer.MAX_VALUE);
        SAFE_TIME = builder
                .comment("Time above which the player starts gaining max HP. (s)")
                .translation("config.stonkstimecore.safeTime")
                .defineInRange("safeTime", 21600, 0, Integer.MAX_VALUE); // 6h
        DANGER_TIME = builder
                .comment("Time under which the player starts losing max HP. (s)")
                .translation("config.stonkstimecore.dangerTime")
                .defineInRange("dangerTime", 1800, 0, Integer.MAX_VALUE); // 30mins
        DT_FOR_GAIN_1HP = builder
                .comment("Time needed to get 1 additional max HP once above safeTime. (s)")
                .translation("config.stonkstimecore.dtForGain1HP")
                .defineInRange("dtForGain1HP", 3600, 1, Integer.MAX_VALUE);
        DT_FOR_LOSE_1HP = builder
                .comment("Time needed to lose 1 additional max HP once below dangerTime. (s)")
                .translation("config.stonkstimecore.dtForLose1HP")
                .defineInRange("dtForLose1HP", 3*60, 1, Integer.MAX_VALUE);
        MAX_HP = builder
                .comment("Maximum HP a player can achieve through time.")
                .translation("config.stonkstimecore.maxHP")
                .defineInRange("maxHP",20, 0, 60);
        MIN_HP = builder
                .comment("Minimum HP a player can lose through time.")
                .translation("config.stonkstimecore.minHP")
                .defineInRange("minHP",10, 0, 20);
        DEATH_LOSS = builder
                .comment("Fraction of money that should be lost on player death.")
                .translation("config.stonkstimecore.deathLoss")
                .defineInRange("deathLoss",0.1, 0, 1);
        DEATH_CAP = builder
                .comment("Maximum amount of time that can be lost on death, in seconds")
                .translation("config.stonkstimecore.deathCap")
                .defineInRange("deathCap", 3600, 0, Integer.MAX_VALUE);

        builder.translation("config.stonkstimecore.selling").push("SCT Selling");
        SCT_GOLDEN_TICKET_PROBABILITY = builder
                .comment("Probability for a single item to turn into a golden ticket upon deconstruction.")
                .translation("config.stonkstimecore.goldenTicketProbability")
                .defineInRange("goldenTicketProbability", 0.0002, 0, 1);
        SCT_GOLDEN_TICKET_ADDITIONAL_PROBABILITY = builder
                .comment("Max additional probability for a single item to turn into a golden ticket upon deconstruction, based on the Item's price.")
                .translation("config.stonkstimecore.goldenTicketAdditionalProbability")
                .defineInRange("goldenTicketAdditionalProbability", 0.0008, 0, 1);
        SCT_REDUCTION_CHARACTERISTIC_AMOUNT = builder
                .comment("For an item with a default SCT of 1, how many items should be sold before losing 50% of the price compared to the minimum?")
                .translation("config.stonkstimecore.SCTReductionCharacteristicAmount")
                .defineInRange("SCTReductionCharacteristicAmount", 8000, 1, Integer.MAX_VALUE);
        SCT_REDUCTION_LIMIT_PROPORTION = builder
                .comment("For an item with price P, how low can its value fall, as a fraction of P. A value of 0.1 means that the item will not fall lower than 10% of P.")
                .translation("config.stonkstimecore.SCTReductionLimitProportion")
                .defineInRange("SCTReductionLimitProportion", 0.1f, 0, 1);
        SCT_REDUCTION_TIME = builder
                .comment("How many hours should a transaction count towards decreasing an item's price?")
                .translation("config.stonkstimecore.SCTReductionTime")
                .defineInRange("SCTReductionTime", 72, 1, 720);
        RANDOMIUM_LOG_MEAN = builder
                .comment("When converting randomium, what is the average of the conversion value, in log scale. A value of 2 means that 50% of values lie under 10^2 = 100.")
                .translation("config.stonkstimecore.RandomiumLogMean")
                .defineInRange("randomiumLogMean",2f, -3,5);
        RANDOMIUM_LOG_ERROR = builder
                .comment("When converting randomium, what is the standard deviation of the conversion value, in log scale.")
                .translation("config.stonkstimecore.RandomiumLogStd")
                .defineInRange("randomiumLogStd",0.8f, 0.00001f,3.5f);

        builder.translation("config.stonkstimecore.bankrupt").push("Bankrupt");
        MALUS_AVERAGE_TIME = builder
                .comment("How long, in seconds, should a malus apply to a bankrupt player on average.")
                .translation("config.stonkstimecore.malusTime")
                .defineInRange("malusTime", 600, 1, Integer.MAX_VALUE);
        TIME_PLAYED_DEBT_TIME = builder
                .comment("How long should the player have played to get an additional debt of timePlayedDebtFactor, in hours? The formula is debt = D * ln_2(1 + h/H), where this is H.")
                .translation("config.stonkstimecore.timePlayedDebtTime")
                .defineInRange("timePlayedDebtTime", 6f, Double.MIN_VALUE, Double.MAX_VALUE);
        TIME_PLAYED_DEBT_COEFFICIENT = builder
                .comment("The amount of additional debt that should be obtained after playing of timePlayedDebtTime, in hours? The formula is debt = D * ln_2(1 + h/H), where this is D.")
                .translation("config.stonkstimecore.timePlayedDebtFactor")
                .defineInRange("timePlayedDebtFactor", 3f, 0, Double.MAX_VALUE);
        DEBT_INTEREST = builder
                .comment("How much interest is added onto the accumulated debt. A value of 0.5 means every second, 1.5s are added to the player's debt.")
                .translation("config.stonkstimecore.debtInterest")
                .defineInRange("debtInterest",0.5f, 0, Float.MAX_VALUE);
        BANKRUPT_DEBT_COEFFICIENT = builder
                .comment("How much additional debt should be added with the amount of bankrupts, in hours. If a player has N bankrupts, the debt is bankruptDebtCoefficient x N")
                .translation("config.stonkstimecore.bankruptDebtCoefficient")
                .defineInRange("bankruptDebtCoefficient",1, 0, Float.MAX_VALUE);
        FREE_MONEY_GRACE = builder
                .comment("How much free additional time should a player out of bankruptcy gain, in order to not immediately fall in bankruptcy again, in seconds.")
                .translation("config.stonkstimecore.gracePeriodFreeMoney")
                .defineInRange("gracePeriodFreeMoney", 1800, 0, Integer.MAX_VALUE);
        DURATION_GRACE = builder
                .comment("Duration of the grace period, during which SCT transactions are lowered, in seconds.")
                .translation("config.stonkstimecore.graceDuration")
                .defineInRange("graceDuration", 14400, 0, Integer.MAX_VALUE);
        SELL_MALUS_GRACE = builder
                .comment("How much less should a SCT transaction give, where 1 means 100% of the money is lost and 0 means 0%.")
                .translation("config.stonkstimecore.graceSellMalus")
                .defineInRange("graceSellMalus", 0.2f, 0, 1);
        BANKRUPTCY_AD_INTERVAL = builder
                .comment("Seconds between two fake ads shown to a bankrupt player. The first one shows up 20s after going bankrupt. 0 turns the ads off.")
                .translation("config.stonkstimecore.bankruptcyAdInterval")
                .defineInRange("bankruptcyAdInterval", 180, 0, Integer.MAX_VALUE);
        DEBT_COLLECTOR_ENABLED = builder
                .comment("Whether the Debt Collector hunts bankrupt players (and, some nights, players that are not bankrupt yet).")
                .translation("config.stonkstimecore.debtCollectorEnabled")
                .define("debtCollectorEnabled", true);
        DEBT_COLLECTOR_COOLDOWN_BANKRUPT = builder
                .comment("Average time, in seconds, before the Debt Collector comes for a bankrupt player, after going bankrupt or after its last catch. The actual delay is drawn between 50% and 150% of this value.")
                .translation("config.stonkstimecore.debtCollectorCooldown")
                .defineInRange("debtCollectorCooldown", 1800, 10, Integer.MAX_VALUE);
        DEBT_COLLECTOR_PENALTY_BANKRUPT = builder
                .comment("Time, in seconds, added to the debt of a caught bankrupt player.")
                .translation("config.stonkstimecore.debtCollectorBankruptPenalty")
                .defineInRange("debtCollectorBankruptPenalty", 3600, 0, Integer.MAX_VALUE);
        DEBT_COLLECTOR_PENALTY_NOT_BANKRUPT = builder
                .comment("Time, in seconds, subtracted from a non bankrupt player when caught.")
                .translation("config.stonkstimecore.debtCollectorNonBankruptPenalty")
                .defineInRange("debtCollectorNonBankruptPenalty", 7200, 0, Integer.MAX_VALUE);
        DEBT_COLLECTOR_NIGHT_CHANCE = builder
                .comment("Chance, each night, that the Debt Collector hunts a random player that is not bankrupt. 0 turns the night hunts off.")
                .translation("config.stonkstimecore.debtCollectorNightChance")
                .defineInRange("debtCollectorNightChance", 0.1, 0, 1);
        DEBT_COLLECTOR_NIGHT_DURATION_NOT_BANKRUPT = builder
                .comment("How long, in seconds, a night hunt lasts before the Debt Collector gives up.")
                .translation("config.stonkstimecore.debtCollectorNightDuration")
                .defineInRange("debtCollectorNightDuration", 600, 10, Integer.MAX_VALUE);
        DEBT_COLLECTOR_SPEED = builder
                .comment("Movement speed attribute of the Debt Collector. 0.1 is a walking player, 0.23 a zombie. Once within 10 blocks, it walks 30% faster.")
                .translation("config.stonkstimecore.debtCollectorSpeed")
                .defineInRange("debtCollectorSpeed", 0.2, 0.01, 1);



        builder.pop();
        builder.translation("config.stonkstimecore.sre").push("SRE");

        SRE_GAIN_AMOUNT = builder
                .comment("Average amount of time (in seconds) gained for event WinMoney.")
                .translation("config.stonkstimecore.sre.gainAmount")
                .defineInRange("gainAmount", 3600f, 0, Integer.MAX_VALUE);
        SRE_GAIN_ERROR = builder
                .comment("Standard deviation of time (in seconds) gained for event WinMoney.")
                .translation("config.stonkstimecore.sre.gainError")
                .defineInRange("gainError", 600f, 0, Integer.MAX_VALUE);
        SRE_LOSS_AMOUNT = builder
                .comment("Average amount of time (in seconds) lost for event WinMoney.")
                .translation("config.stonkstimecore.sre.lossAmount")
                .defineInRange("lossAmount", 1800f, 0, Integer.MAX_VALUE);
        SRE_LOSS_ERROR = builder
                .comment("Standard deviation of time (in seconds) lost for event WinMoney.")
                .translation("config.stonkstimecore.sre.lossError")
                .defineInRange("lossError", 300f, 0, Integer.MAX_VALUE);
        SRE_TP_DISTANCE = builder
                .comment("Radius in which the player will be teleported.")
                .translation("config.stonkstimecore.sre.tpDistance")
                .defineInRange("tpDistance", 1000f, 0, 10000);
        SRE_TP_PROBABILITY = builder
                .comment("Probability for the player to be teleported in front of a moving train.")
                .translation("config.stonkstimecore.sre.tpProbability")
                .defineInRange("tpProbability", 0.8f, 0, 1);
        SRE_LIFELINK_DURATION = builder
                .comment("Duration (in seconds) for the lifelink effect.")
                .translation("config.stonkstimecore.sre.lifelinkDuration")
                .defineInRange("lifelinkDuration", 3600, 1, Integer.MAX_VALUE);
        SRE_HOT_POTATO_DURATION = builder
                .comment("Duration (in seconds) until the hot potato kills the player.")
                .translation("config.stonkstimecore.sre.hotPotatoDuration")
                .defineInRange("hotPotatoDuration", 600, 1, Integer.MAX_VALUE);
        SRE_SLOW_DOWN_FACTOR = builder
                .comment("Factor by which to slow down time. 1 is 20tps, 0 freezes time completely.")
                .translation("config.stonkstimecore.sre.slowDownFactor")
                .defineInRange("slowDownFactor", 0.25, 0, 1);
        SRE_SLOW_DOWN_DURATION = builder
                .comment("Duration (in seconds, absolute time) during which time will be slowed down.")
                .translation("config.stonkstimecore.sre.slowDownDuration")
                .defineInRange("slowDownDuration", 60, 1, Integer.MAX_VALUE);
        SRE_SPEED_UP_FACTOR = builder
                .comment("Factor by which to speed up time. 1 is 20tps.")
                .translation("config.stonkstimecore.sre.speedUpFactor")
                .defineInRange("speedUpFactor", 4f, 1, 100);
        SRE_SPEED_UP_DURATION = builder
                .comment("Duration (in seconds, absolute time) during which time will be sped up.")
                .translation("config.stonkstimecore.sre.speedUpDuration")
                .defineInRange("speedUpDuration", 60, 1, Integer.MAX_VALUE);
        SRE_LUCKY_SCT_DURATION = builder
                .comment("Duration (in seconds) during which SCT generation is multiplied.")
                .translation("config.stonkstimecore.sre.luckySCTDuration")
                .defineInRange("luckySCTDuration", 900, 1, Integer.MAX_VALUE);
        SRE_TIMELESS_DURATION = builder
                .comment("Duration (in seconds) during which incoming damage drops money.")
                .translation("config.stonkstimecore.sre.timelessDuration")
                .defineInRange("timelessDuration", 600, 1, Integer.MAX_VALUE);
        SRE_TIMELESS_LOSS = builder
                .comment("Amount of money to lose on incoming damage.")
                .translation("config.stonkstimecore.sre.timelessLoss")
                .defineInRange("timelessLoss", 30, 0, Integer.MAX_VALUE);
        SRE_GROWTH_SPURT_DURATION = builder
                .comment("Duration (in seconds) during which the entity will be taller.")
                .translation("config.stonkstimecore.sre.growthSpurtDuration")
                .defineInRange("growthSpurtDuration",120, 1, Integer.MAX_VALUE);
        SRE_GROWTH_SPURT_FACTOR = builder
                .comment("Percent by which to increment the size of the entity, so at 0.5, a 2m tall player will be 3m at level 1, 4m at level 2, etc.")
                .translation("config.stonkstimecore.sre.growthSpurtFactor")
                .defineInRange("growthSpurtFactor",0.5f, 0, 10);
        SRE_SHRINKFLATION_DURATION = builder
                .comment("Duration (in seconds) during which the entity will be shorter.")
                .translation("config.stonkstimecore.sre.shrinkflationDuration")
                .defineInRange("shrinkflationDuration",120, 1, Integer.MAX_VALUE);
        SRE_SHRINKFLATION_FACTOR = builder
                .comment("Factor by which to divide the base size of the entity, multiplied by the level, so at 1.25, a 2m tall player will be 1.6m at level 1, 0.8m at level 2, etc.")
                .translation("config.stonkstimecore.sre.shrinkflationFactor")
                .defineInRange("shrinkflationFactor",1.25f, 1, Integer.MAX_VALUE);
        SRE_MIRROR_DURATION = builder
                .comment("Duration (in seconds) during which the camera will be flipped.")
                .translation("config.stonkstimecore.sre.mirrorDuration")
                .defineInRange("mirrorDuration",180, 0, Integer.MAX_VALUE);

        builder.pop();
        builder.translation("config.stonkstimecore.database").push("Database");
        ENABLE_SQL_STATS = builder
                .comment("Enable analytics writes to the embedded SQLite database (bank snapshots + SCT transactions).",
                        "The database is a single file (stonkstime.db) inside the world save — no external server required,",
                        "so this works the same in singleplayer and on a dedicated server.",
                        "Enabled by default; set to false to skip all analytics SQL.")
                .translation("config.stonkstimecore.database.enableSqlStats")
                .define("enableSqlStats", true);
        BANK_SAVE_INTERVAL_SECONDS = builder
                .comment("Cron interval (wall-clock seconds) for periodic bank balance snapshots to SQLite.",
                        "Uses a background scheduler, not server ticks. Minimum 1 second.")
                .translation("config.stonkstimecore.database.bankSaveIntervalSeconds")
                .defineInRange("bankSaveIntervalSeconds", 10, 1, Integer.MAX_VALUE);
        GRAFANA_SNAPSHOT_INTERVAL_SECONDS = builder
                .comment("Cron interval (wall-clock seconds) for writing a non-WAL copy of the database",
                        "(stonkstime-export.db) that Grafana can read. The live DB uses WAL, whose shared",
                        "memory cannot be mmap'd over Docker bind mounts, so Grafana must read this copy.",
                        "Set to 0 to disable the snapshot (e.g. if Grafana reads the live file natively).")
                .translation("config.stonkstimecore.database.grafanaSnapshotIntervalSeconds")
                .defineInRange("grafanaSnapshotIntervalSeconds", 15, 0, Integer.MAX_VALUE);
        MONEY_GRAPH_WINDOW_MINUTES = builder
                .comment("Time span (minutes) of the money graph shown in the player list (tab), e.g. 30, 60 or 240.",
                        "Needs enableSqlStats.")
                .translation("config.stonkstimecore.database.moneyGraphWindowMinutes")
                .defineInRange("moneyGraphWindowMinutes", 240, 5, 24 * 60);

        builder.pop();
    }

}
