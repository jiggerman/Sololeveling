package local.shadowrelease;

import com.monarchslegacy.core.dungeon.castle.CastleRules;
import local.shadowrelease.EncounterRules.Zone;
import static local.shadowrelease.EncounterRules.*;
import static local.shadowrelease.EncounterRules.Zone.*;

final class EncounterTest {
    private static void expect(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }

    static void run() {
        for (int wave = 0; wave <= 40; wave++) {
            boolean fourth = wave > 0 && wave % 4 == 0;
            boolean fifth = wave > 0 && wave % 5 == 0;
            for (int s = 0; s <= 600; s++) {
                int t = s < 5 || s >= 400 ? 0 : s < 120 ? 1 : s < 300 ? 3 : 4;
                int p = s < 8 || s >= 600 ? 0 : s < 480 ? 1 : 2;
                expect(eliteCount(TRIAL,s,wave,0,0) == (fourth ? t : 0), "trial elites");
                expect(eliteCount(PENALTY,s,wave,0,0) == (fifth ? p : 0), "penalty elites");
            }
        }
        for (int floor = 1; floor <= 100; floor++) {
            var normal = DungeonWaves.castle(floor);
            var rule = ambush(CASTLE, floor, false);
            if (normal.count() == 0) {
                expect(castleEliteCap(floor)==0 && rule.limit()==0, "excluded floor " + floor);
                continue;
            }
            expect(CastleRules.hasWaves(floor), "original gate");
            expect(!CastleRules.stairsOpen(floor,0,false,false,1), "closed");
            expect(CastleRules.stairsOpen(floor,Integer.MAX_VALUE,true,false,1), "open");
            expect(castleEliteCap(floor) == 1 + floor/20, "castle cap");
            for (int roll = 0; roll < 100; roll++) {
                expect(eliteCount(CASTLE,floor,1,normal.elitePercent(),roll) ==
                        (roll < normal.elitePercent() ? 1 : 0), "elite roll");
                int chance = floor < 10 ? 0 : floor < 30 ? 10 : floor < 50 ? 15 : floor < 75 ? 20 : 25;
                expect(rule.due(3,0,100,roll,true) == (roll < chance), "castle roll");
                expect(!rule.due(2,0,100,roll,true) && !rule.due(3,2,100,roll,true), "cadence and limit");
            }
        }
        expect(ambush(TRIAL,59,false).limit()==0 && ambush(TRIAL,60,false).limit()==4, "trial gate");
        expect(ambush(PENALTY,44,true).limit()==0 && ambush(PENALTY,45,true).percent()==45, "desert gate");
        var clock = new EncounterClock(PENALTY,0,160,0);
        expect(!clock.stationary(0,0,0) && !clock.stationary(599,4,0)
                && clock.stationary(600,4,0) && !clock.stationary(601,4.1,0), "stationary");
        expect(!clock.ready(159) && clock.ready(160), "first wave");
        clock.advance(160,8,DungeonWaves.penalty(8),6,2,false,n -> 0,
                (a,b,c,d,e) -> { throw new AssertionError("full arena"); });
        expect(clock.completed()==0 && !clock.ready(559), "no backlog");
        clock.advance(560,28,DungeonWaves.penalty(28),0,2,false,n -> 0,(a,b,c,d,e) -> 0);
        expect(clock.completed()==0, "unsafe positions");
        simulate(TRIAL, 420*20, 20, 4);
        simulate(PENALTY, 600*20, 20, 7);
        simulate(CASTLE, 240*20, 1, 2);
        composition();
        var progress = new TrialProgress();
        var members = new java.util.ArrayList<java.util.UUID>();
        var kinds = new java.util.HashMap<java.util.UUID,com.monarchslegacy.core.dungeon.trial.TrialMachine.Kind>();
        var summon = java.util.UUID.randomUUID();
        progress.count(summon);
        progress.collect(members, kinds, 12);
        progress.collect(members, kinds, 12);
        expect(members.size()==1 && kinds.get(summon)==com.monarchslegacy.core.dungeon.trial.TrialMachine.Kind.ESCORT,
                "summoned knight registered exactly once");
        System.out.println("PASS: encounter timing, elite rolls, warnings, cooldowns, limits and special floors");
    }

    private static void composition() {
        var trial = new EncounterClock(TRIAL,0,0,3);
        int[] counts = new int[4];
        for (int tick=7200; tick<=7260; tick+=20) {
            trial.advance(tick,tick/20,DungeonWaves.trial(tick/20),counts[0],4,false,n -> n-1,
                    (mage,elite,attack,index,space) -> {
                counts[0]++;
                if (mage) counts[1]++;
                if (elite) counts[2]++;
                if (elite && mage) counts[3]++;
                return 1;
            });
        }
        expect(java.util.Arrays.equals(counts,new int[]{11,3,4,1}) && trial.completed()==4,
                "split elite trial wave");
        var castle = new EncounterClock(CASTLE,91,0,0);
        int[] mounted = new int[1];
        castle.advance(0,91,DungeonWaves.castle(91),22,0,false,n -> 0,(mage,elite,attack,index,space) -> {
            expect(!elite && space<=3-mounted[0],"mounted capacity");
            int group = Math.min(2,space);
            mounted[0]+=group;
            return group;
        });
        expect(mounted[0]==3,"mounted wave reaches cap");
    }

    private static void simulate(Zone zone, int end, int step, int limit) {
        var clock = new EncounterClock(zone,0,zone == CASTLE ? 50 : 0,0);
        int warning = -1, previous = -10000, ambushes = 0;
        for (int tick=0; tick<=end; tick+=step) {
            int stage = zone == CASTLE ? 98 : tick/20;
            var wave = switch (zone) {
                case CASTLE -> DungeonWaves.castle(stage);
                case PENALTY -> DungeonWaves.penalty(stage);
                case TRIAL -> DungeonWaves.trial(stage);
            };
            int[] batch = new int[3];
            boolean warn = clock.advance(tick,stage,wave,0,5,false,n -> 0,(mage,elite,attack,index,space) -> {
                batch[0]++;
                if (attack && index==0) batch[1]++;
                if (elite) batch[2]++;
                return 1;
            });
            expect(batch[0] <= 4 && batch[0] <= wave.count()+1, "tick budget");
            if (wave.count()==0) expect(batch[0]==0, "quiet");
            if (warn) {
                expect(warning==-1,"duplicate warning");
                warning=tick;
            }
            if (batch[1]>0) {
                expect(warning>=0 && tick-warning==(zone==CASTLE ? 30 : 40),"telegraph");
                expect(tick-previous>=ambush(zone,stage,false).cooldownSeconds()*20,"cooldown");
                previous=tick;
                warning=-1;
                ambushes++;
            }
        }
        expect(ambushes==limit && warning==-1, "ambush count " + zone + " " + ambushes);
    }
}
