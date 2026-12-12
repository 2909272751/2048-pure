package com.pure2048.games;

import com.pure2048.games.ddz.Poker;
import com.pure2048.games.ddz.PokerHelper;
import com.pure2048.games.ddz.PokerLevel;
import com.pure2048.games.ddz.PokerSell;
import com.pure2048.games.ddz.PokerType;
import com.pure2048.games.ddz.SellType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Rules tests for the ported Doudizhu engine (Apache-2.0 ratel). */
public final class DdzTests {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        testDeal();
        testCardTypes();
        testValidSells();
        testBombs();

        System.out.println();
        System.out.println("---------------------------------------------");
        System.out.println("DDZ TESTS PASSED: " + passed + "   FAILED: " + failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL  " + name + "  " + detail);
        }
    }

    private static void eq(String name, Object expected, Object actual) {
        boolean same = expected == null ? actual == null : expected.equals(actual);
        if (same) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL  " + name + "  expected=" + expected + " actual=" + actual);
        }
    }

    /** Builds a card by numeric level (3..17) with a rotating suit. */
    private static Poker card(int level, int suitIndex) {
        PokerLevel pl = null;
        for (PokerLevel candidate : PokerLevel.values()) {
            if (candidate.getLevel() == level) {
                pl = candidate;
                break;
            }
        }
        if (pl == null) {
            throw new IllegalArgumentException("no card level " + level);
        }
        PokerType[] suits = {PokerType.SPADE, PokerType.HEART, PokerType.CLUB, PokerType.DIAMOND};
        PokerType type = level >= 16 ? PokerType.BLANK : suits[suitIndex % suits.length];
        return new Poker(pl, type);
    }

    private static List<Poker> hand(int... levels) {
        List<Poker> list = new ArrayList<Poker>();
        int[] used = new int[20];
        for (int level : levels) {
            list.add(card(level, used[level]++));
        }
        return list;
    }

    // ------------------------------------------------------------------ tests

    private static void testDeal() {
        List<List<Poker>> deal = PokerHelper.distributePoker();
        eq("ddz.dealHands", 4, deal.size());
        int total = 0;
        Set<String> seen = new HashSet<String>();
        boolean dup = false;
        for (int i = 0; i < deal.size(); i++) {
            List<Poker> pile = deal.get(i);
            total += pile.size();
            if (i < 3) {
                eq("ddz.dealSize" + i, 17, pile.size());
            } else {
                eq("ddz.bottomSize", 3, pile.size());
            }
            for (Poker poker : pile) {
                String key = poker.getLevel().getLevel() + ":" + poker.getType().name();
                if (!seen.add(key)) {
                    dup = true;
                }
            }
        }
        eq("ddz.dealTotal", 54, total);
        check("ddz.dealUnique", !dup, "duplicate card in deal");
    }

    private static void testCardTypes() {
        eq("ddz.single", SellType.SINGLE, PokerHelper.checkPokerType(hand(5)).getSellType());
        eq("ddz.pair", SellType.DOUBLE, PokerHelper.checkPokerType(hand(5, 5)).getSellType());
        eq("ddz.trio", SellType.THREE, PokerHelper.checkPokerType(hand(5, 5, 5)).getSellType());
        eq("ddz.trioSingle", SellType.THREE_ZONES_SINGLE,
                PokerHelper.checkPokerType(hand(5, 5, 5, 9)).getSellType());
        eq("ddz.trioDouble", SellType.THREE_ZONES_DOUBLE,
                PokerHelper.checkPokerType(hand(5, 5, 5, 9, 9)).getSellType());
        eq("ddz.straight", SellType.SINGLE_STRAIGHT,
                PokerHelper.checkPokerType(hand(3, 4, 5, 6, 7)).getSellType());
        eq("ddz.doubleStraight", SellType.DOUBLE_STRAIGHT,
                PokerHelper.checkPokerType(hand(3, 3, 4, 4, 5, 5)).getSellType());
        // A 7-long run is a legal straight, a 4-long or 13-long run is not.
        eq("ddz.straightTooShort", SellType.ILLEGAL,
                PokerHelper.checkPokerType(hand(3, 4, 5, 6)).getSellType());
        // 2s and both kings cannot join a straight.
        eq("ddz.straightNoTwo", SellType.ILLEGAL,
                PokerHelper.checkPokerType(hand(11, 12, 13, 14, 15)).getSellType());
        eq("ddz.illegalMixed", SellType.ILLEGAL,
                PokerHelper.checkPokerType(hand(3, 4)).getSellType());
        // A lone 小王 is just a single, and 大王+小王 is the king bomb. A pair of
        // 小王 cannot exist in a real deck, so it is not exercised here.
        eq("ddz.smallJokerSingle", SellType.SINGLE,
                PokerHelper.checkPokerType(hand(16)).getSellType());
        eq("ddz.bigJokerSingle", SellType.SINGLE,
                PokerHelper.checkPokerType(hand(17)).getSellType());
    }

    private static void testValidSells() {
        // Last play was a single 4: only singles higher than 4 may answer.
        PokerSell last = PokerHelper.checkPokerType(hand(4));
        eq("ddz.lastIsSingle", SellType.SINGLE, last.getSellType());
        List<PokerSell> replies = PokerHelper.validSells(last, hand(3, 5, 6, 9, 9));
        boolean hasSmaller = false;
        boolean hasBigger = false;
        for (PokerSell sell : replies) {
            if (sell.getSellType() == SellType.SINGLE) {
                int level = sell.getSellPokers().get(0).getLevel().getLevel();
                if (level <= 4) {
                    hasSmaller = true;
                }
                if (level > 4) {
                    hasBigger = true;
                }
            }
        }
        check("ddz.replyHasBigger", hasBigger, "no higher single offered");
        check("ddz.replyNoSmaller", !hasSmaller, "offered a single that cannot beat 4");

        // A pair cannot answer a single.
        List<PokerSell> pairReplies = PokerHelper.validSells(last, hand(9, 9, 9, 9));
        boolean pairOffered = false;
        for (PokerSell sell : pairReplies) {
            if (sell.getSellType() == SellType.DOUBLE) {
                pairOffered = true;
            }
        }
        check("ddz.pairCannotAnswerSingle", !pairOffered, "a pair answered a single");

        // Facing a pair, only a higher pair (or a bomb) may answer.
        PokerSell lastPair = PokerHelper.checkPokerType(hand(8, 8));
        List<PokerSell> pairSells = PokerHelper.validSells(lastPair, hand(9, 9, 3, 3));
        boolean goodPair = false;
        boolean badPair = false;
        for (PokerSell sell : pairSells) {
            if (sell.getSellType() == SellType.DOUBLE) {
                int level = sell.getSellPokers().get(0).getLevel().getLevel();
                if (level == 9) {
                    goodPair = true;
                }
                if (level == 3) {
                    badPair = true;
                }
            }
        }
        check("ddz.pairReplyHigher", goodPair, "higher pair not offered");
        check("ddz.pairReplyNoLower", !badPair, "lower pair offered");
    }

    private static void testBombs() {
        PokerSell bomb = PokerHelper.checkPokerType(hand(7, 7, 7, 7));
        eq("ddz.bomb", SellType.BOMB, bomb.getSellType());

        PokerSell kingBomb = PokerHelper.checkPokerType(hand(16, 17));
        eq("ddz.kingBomb", SellType.KING_BOMB, kingBomb.getSellType());

        // A bomb can answer any non-bomb play.
        PokerSell lastStraight = PokerHelper.checkPokerType(hand(3, 4, 5, 6, 7));
        List<PokerSell> withBomb = PokerHelper.validSells(lastStraight, hand(9, 9, 9, 9));
        boolean bombOffered = false;
        for (PokerSell sell : withBomb) {
            if (sell.getSellType() == SellType.BOMB) {
                bombOffered = true;
            }
        }
        check("ddz.bombBeatsStraight", bombOffered, "bomb not offered against a straight");

        // Facing the rocket, nothing answers at all — not even a bomb.
        List<PokerSell> vsRocket = PokerHelper.validSells(kingBomb, hand(8, 8, 8, 8));
        check("ddz.rocketUnbeatable", vsRocket.isEmpty(),
                "a bomb was offered as a reply to the rocket");
        List<PokerSell> rocketVsBomb = PokerHelper.validSells(bomb, hand(16, 17));
        boolean rocketOffered = false;
        for (PokerSell sell : rocketVsBomb) {
            if (sell.getSellType() == SellType.KING_BOMB) {
                rocketOffered = true;
            }
        }
        check("ddz.rocketBeatsBomb", rocketOffered,
                "the rocket should answer a bomb");

        // Facing a bomb, only a bigger bomb or the king bomb answers.
        List<PokerSell> vsBomb = PokerHelper.validSells(bomb, hand(8, 8, 8, 8));
        boolean biggerOffered = false;
        for (PokerSell sell : vsBomb) {
            if (sell.getSellType() == SellType.BOMB
                    && sell.getSellPokers().get(0).getLevel().getLevel() == 8) {
                biggerOffered = true;
            }
        }
        check("ddz.biggerBombAnswers", biggerOffered, "bigger bomb not offered");

        List<PokerSell> vsBombLow = PokerHelper.validSells(bomb, hand(5, 5, 5, 5));
        boolean lowerOffered = false;
        for (PokerSell sell : vsBombLow) {
            if (sell.getSellType() == SellType.BOMB) {
                lowerOffered = true;
            }
        }
        check("ddz.lowerBombRejected", !lowerOffered, "lower bomb answered a bomb");
    }
}
