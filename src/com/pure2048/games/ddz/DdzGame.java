package com.pure2048.games.ddz;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Doudizhu game state machine: deal, bid for landlord, play turns, settle.
 *
 * <p>Cards are stored as DouZero-style ids (3..14 = 3..A, 17 = 2, 20 = small
 * joker, 30 = big joker) and converted to ratel {@link Poker} objects only when
 * the rules engine needs them.
 */
public final class DdzGame {

    /** Seat order used everywhere: landlord, then the seat after it, then before. */
    public static final int LANDLORD = 0;
    public static final int DOWN = 1;
    public static final int UP = 2;

    public enum Phase {
        BIDDING, GRABBING, DOUBLING, PLAYING, OVER
    }

    private final Random random;
    private final int[][] hands = new int[3][];
    private final int[] bottom = new int[3];
    private final List<int[]>[] played = newListArray();
    private final int[] playedCount = new int[3];

    private Phase phase;
    private int landlordPos;
    private int bidPos;
    private int bidCount;
    private int firstBidPos;
    private int currentPos;
    private int[] lastPlay;
    private int lastPlayPos = -1;
    private int passStreak;
    private int bombNum;
    private int winnerPos = -1;
    /** The 54-card pack. It persists between rounds so "no shuffle" can reuse it. */
    private final List<Integer> deck = new ArrayList<Integer>(54);
    /** When false the pack keeps its previous order, so deals repeat exactly. */
    private boolean shuffleMode = true;
    private boolean deckBuilt;
    /** Provisional landlord while grabs are still being decided. */
    private int candidateLandlord = -1;
    private int grabSteps;
    private int doubleSteps;
    private int bidMultiplier = 1;
    private final boolean[] doubleFlags = new boolean[3];
    private int baseScore = 1;
    /** Set when all three seats declined to call, so the UI can redeal instead. */
    private boolean forcedLandlord;
    /** Every action in order; an empty array means a pass. */
    private final List<int[]> actionSeq = new ArrayList<int[]>();
    /** Actions of the trick currently on the table, for the table display. */
    private final List<int[]> trickActions = new ArrayList<int[]>();
    private final List<Integer> trickSeats = new ArrayList<Integer>();
    /** Last non-empty action per seat. */
    private final int[][] lastMovePerSeat = new int[3][];

    @SuppressWarnings("unchecked")
    private static List<int[]>[] newListArray() {
        List<int[]>[] lists = new List[3];
        for (int i = 0; i < 3; i++) {
            lists[i] = new ArrayList<int[]>();
        }
        return lists;
    }

    public DdzGame() {
        this(System.nanoTime());
    }

    public DdzGame(long seed) {
        this.random = new Random(seed);
        startNewRound();
    }

    /** Deals a fresh round and enters bidding. */
    public void startNewRound() {
        // The pack is built once. Shuffle mode randomises it every round; the
        // "no shuffle" mode keeps the previous order so the deal repeats.
        if (!deckBuilt) {
            for (int rank = 3; rank <= 14; rank++) {
                for (int copy = 0; copy < 4; copy++) {
                    deck.add(rank);
                }
            }
            for (int copy = 0; copy < 4; copy++) {
                deck.add(17);
            }
            deck.add(20);
            deck.add(30);
            deckBuilt = true;
        }
        if (shuffleMode) {
            Collections.shuffle(deck, random);
        }

        for (int i = 0; i < 3; i++) {
            int[] hand = new int[17];
            for (int j = 0; j < 17; j++) {
                hand[j] = deck.get(i * 17 + j);
            }
            hands[i] = hand;
            played[i].clear();
            playedCount[i] = 0;
        }
        for (int i = 0; i < 3; i++) {
            bottom[i] = deck.get(51 + i);
        }
        lastPlay = null;
        lastPlayPos = -1;
        passStreak = 0;
        bombNum = 0;
        actionSeq.clear();
        trickActions.clear();
        trickSeats.clear();
        for (int i = 0; i < 3; i++) {
            lastMovePerSeat[i] = null;
        }
        winnerPos = -1;
        phase = Phase.BIDDING;
        bidCount = 0;
        bidPos = random.nextInt(3);
        firstBidPos = bidPos;
        currentPos = bidPos;
        forcedLandlord = false;
    }

    // ------------------------------------------------------------- bidding

    /** Forces a specific seat to bid first, e.g. so the human always opens. */
    public void setBidStart(int seat) {
        if (phase != Phase.BIDDING) {
            return;
        }
        bidPos = seat % 3;
        firstBidPos = bidPos;
        currentPos = bidPos;
        bidCount = 0;
    }

    /** Enables or disables shuffling the pack between rounds. */
    public void setShuffleMode(boolean shuffle) {
        this.shuffleMode = shuffle;
    }

    public boolean shuffleMode() {
        return shuffleMode;
    }

    public int bidPosition() {
        return bidPos;
    }

    /** Seat that must decide 抢地主 now, or -1 when that stage is closed. */
    public int grabPosition() {
        return phase == Phase.GRABBING ? grabSeatFor(grabSteps, candidateLandlord) : -1;
    }

    /** Seat that must decide 加倍 now, or -1 when that stage is closed. */
    public int doublePosition() {
        return phase == Phase.DOUBLING ? (landlordPos + doubleSteps) % 3 : -1;
    }

    /**
     * Places a 叫地主 bid for the seat whose turn it is. A successful call opens the
     * grab stage rather than starting play immediately.
     */
    public boolean bid(int position, boolean callLandlord) {
        if (phase != Phase.BIDDING || position != bidPos) {
            return false;
        }
        // Like the official client: once someone has called, a "不叫" from the
        // next seat means "不抢", not "call". Decline politely here.
        bidCount++;
        if (callLandlord) {
            becomeCandidate(position);
            return true;
        }
        if (bidCount >= 3) {
            // Nobody called: make the first bidder landlord without a grab stage.
            // The UI normally redeals instead; the flag lets it decide.
            forcedLandlord = true;
            candidateLandlord = firstBidPos;
            bidMultiplier = 1;
            confirmLandlord(firstBidPos);
            startPlaying();
            return true;
        }
        bidPos = nextSeat(bidPos);
        currentPos = bidPos;
        return false;
    }

    private void becomeCandidate(int position) {
        candidateLandlord = position;
        grabSteps = 0;
        bidMultiplier = 1;
        phase = Phase.GRABBING;
    }

    /**
     * Decides whether to 抢地主. Every grab doubles the stake and takes the landlord
     * role from the previous candidate.
     */
    public boolean grab(int position, boolean wantGrab) {
        if (phase != Phase.GRABBING || position != grabPosition()) {
            return false;
        }
        if (wantGrab) {
            candidateLandlord = position;
            bidMultiplier *= 2;
        }
        grabSteps++;
        if (grabSteps >= 2) {
            confirmLandlord(candidateLandlord);
        }
        return true;
    }

    private void confirmLandlord(int position) {
        landlordPos = position;
        // The landlord takes the three bottom cards.
        int[] merged = new int[hands[position].length + 3];
        System.arraycopy(hands[position], 0, merged, 0, hands[position].length);
        for (int i = 0; i < 3; i++) {
            merged[hands[position].length + i] = bottom[i];
        }
        hands[position] = merged;
        phase = Phase.DOUBLING;
        doubleSteps = 0;
        for (int i = 0; i < 3; i++) {
            doubleFlags[i] = false;
        }
    }

    /** One seat decides whether to 加倍; each doubler doubles the stake again. */
    public boolean doubleStake(int position, boolean doubled) {
        if (phase != Phase.DOUBLING || position != doublePosition()) {
            return false;
        }
        doubleFlags[position] = doubled;
        doubleSteps++;
        if (doubleSteps >= 3) {
            startPlaying();
        }
        return true;
    }

    private void startPlaying() {
        phase = Phase.PLAYING;
        currentPos = landlordPos;
        lastPlay = null;
        lastPlayPos = -1;
    }

    private int grabSeatFor(int step, int candidate) {
        int seat = candidate;
        for (int i = 0; i <= step; i++) {
            seat = nextSeat(seat);
        }
        return seat;
    }

    /**
     * Bidding for the app: the player either calls or the game picks a landlord
     * for them. Keeps a round always starting.
     */
    public void forceLandlordIfNeeded() {
        if (phase == Phase.BIDDING) {
            candidateLandlord = bidPos;
            confirmLandlord(bidPos);
            startPlaying();
        }
    }

    public void setLandlord(int position) {
        candidateLandlord = position;
        confirmLandlord(position);
        startPlaying();
    }

    /** True when every bidder declined, so no one wanted the landlord role. */
    public boolean wasForcedLandlord() {
        return forcedLandlord;
    }

    /** Combination the cards form, or ILLEGAL. The UI maps it to a label. */
    public static SellType comboType(int[] cards) {
        if (cards == null || cards.length == 0) {
            return SellType.ILLEGAL;
        }
        return PokerHelper.checkPokerType(toPokers(cards)).getSellType();
    }

    /** True when these cards form a four-of-a-kind bomb or the two jokers. */
    public static boolean isBomb(int[] cards) {
        if (cards == null || cards.length == 0) {
            return false;
        }
        SellType type = PokerHelper.checkPokerType(toPokers(cards)).getSellType();
        return type == SellType.BOMB || type == SellType.KING_BOMB;
    }

    /** Rank bucket 0..12 = 3..A, 13 = small joker, 14 = big joker. */
    public static int rankIndex(int card) {
        if (card == 20) {
            return 13;
        }
        if (card == 30) {
            return 14;
        }
        if (card == 17) {
            return 12;
        }
        return card - 3;
    }

    /**
     * Cards of each rank this seat has NOT seen yet, i.e. still unplayed and not in
     * its own hand. This is what a card counter shows.
     */
    public int[] remainingByRank(int viewerSeat) {
        int[] count = new int[15];
        for (int i = 0; i < 13; i++) {
            count[i] = 4;
        }
        count[13] = 1;
        count[14] = 1;
        for (int card : hands[viewerSeat]) {
            count[rankIndex(card)]--;
        }
        for (int seat = 0; seat < 3; seat++) {
            for (int[] action : played[seat]) {
                for (int card : action) {
                    count[rankIndex(card)]--;
                }
            }
        }
        for (int i = 0; i < count.length; i++) {
            count[i] = Math.max(0, count[i]);
        }
        return count;
    }

    // ------------------------------------------------------------- scoring

    public int baseScore() {
        return baseScore;
    }

    public void setBaseScore(int value) {
        baseScore = Math.max(1, value);
    }

    /** Multiplier earned during bidding: 1 for a plain call, doubled per grab. */
    public int bidMultiplier() {
        return bidMultiplier;
    }

    public int doubledSeatCount() {
        int count = 0;
        for (int i = 0; i < 3; i++) {
            if (doubleFlags[i]) {
                count++;
            }
        }
        return count;
    }

    public boolean isDoubled(int seat) {
        return doubleFlags[seat];
    }

    /** Landlord wins without either farmer ever playing a card. */
    public boolean isSpring() {
        if (winnerPos != landlordPos) {
            return false;
        }
        for (int seat = 0; seat < 3; seat++) {
            if (seat == landlordPos) {
                continue;
            }
            if (hasPlayedAny(seat)) {
                return false;
            }
        }
        return true;
    }

    /** Farmers win while the landlord has only managed a single play. */
    public boolean isAntiSpring() {
        if (winnerPos < 0 || winnerPos == landlordPos) {
            return false;
        }
        return nonEmptyPlayCount(landlordPos) <= 1;
    }

    private boolean hasPlayedAny(int seat) {
        return nonEmptyPlayCount(seat) > 0;
    }

    private int nonEmptyPlayCount(int seat) {
        int count = 0;
        for (int[] action : played[seat]) {
            if (action != null && action.length > 0) {
                count++;
            }
        }
        return count;
    }

    /** Full multiplier: bidding, doublings, bombs and the spring bonus. */
    public int totalMultiplier() {
        int value = bidMultiplier;
        value *= 1 << doubledSeatCount();
        value *= 1 << Math.min(bombNum, 14);
        if (isSpring() || isAntiSpring()) {
            value *= 2;
        }
        return value;
    }

    /** Stake for each farmer; the landlord stakes double that. */
    public int stakePerFarmer() {
        return baseScore * totalMultiplier();
    }

    /** Chips won or lost per seat once the round is over. */
    public int[] seatScores() {
        int[] scores = new int[3];
        if (phase != Phase.OVER || winnerPos < 0) {
            return scores;
        }
        int stake = stakePerFarmer();
        boolean landlordWins = winnerPos == landlordPos;
        for (int seat = 0; seat < 3; seat++) {
            if (seat == landlordPos) {
                scores[seat] = landlordWins ? stake * 2 : -stake * 2;
            } else {
                scores[seat] = landlordWins ? -stake : stake;
            }
        }
        return scores;
    }

    // ------------------------------------------------------------- playing

    public Phase phase() {
        return phase;
    }

    public int landlordPosition() {
        return landlordPos;
    }

    public int currentPosition() {
        return currentPos;
    }

    public int[] hand(int position) {
        return hands[position];
    }

    public int[] bottomCards() {
        return bottom.clone();
    }

    public List<int[]> playedActions(int position) {
        return Collections.unmodifiableList(played[position]);
    }

    public int cardsLeft(int position) {
        return hands[position].length;
    }

    /** Ordered action history, where an empty array stands for a pass. */
    public List<int[]> actionSequence() {
        return Collections.unmodifiableList(actionSeq);
    }

    /** Last non-empty play made by a seat, or null when it has not played yet. */
    public int[] lastMoveOf(int seat) {
        return lastMovePerSeat[seat];
    }

    public int[] lastPlay() {
        return lastPlay;
    }

    public int lastPlayPosition() {
        return lastPlayPos;
    }

    public int bombCount() {
        return bombNum;
    }

    public boolean isOver() {
        return phase == Phase.OVER;
    }

    public int winner() {
        return winnerPos;
    }

    public boolean landlordWon() {
        return winnerPos == landlordPos;
    }

    /** Cards this seat may legally play right now (may contain an empty "pass"). */
    public List<int[]> legalActions(int position) {
        List<Poker> handPokers = toPokers(hands[position]);
        // parsePokerSells only recognises groups among adjacent entries, so the
        // hand must arrive sorted. Without this, triples, bombs and straights
        // held in hand never appear as legal plays at all.
        PokerHelper.sortPoker(handPokers);
        PokerSell lastSell = lastPlay == null ? null : PokerHelper.checkPokerType(toPokers(lastPlay));
        List<PokerSell> sells = PokerHelper.validSells(lastSell, handPokers);
        List<int[]> actions = new ArrayList<int[]>();
        // When leading, a player must play something: drop the pass option.
        if (lastPlay != null) {
            actions.add(new int[0]);
        }
        for (PokerSell sell : sells) {
            if (sell.getSellType() == SellType.ILLEGAL) {
                continue;
            }
            if (sell.getSellPokers() == null || sell.getSellPokers().isEmpty()) {
                continue;
            }
            actions.add(toIds(sell.getSellPokers()));
        }
        return actions;
    }

    /** Plays cards for a seat. Returns false when the move is illegal. */
    public boolean play(int position, int[] cards) {
        if (phase != Phase.PLAYING || position != currentPos) {
            return false;
        }
        if (cards == null || cards.length == 0) {
            return pass(position);
        }
        if (!containsAll(hands[position], cards)) {
            return false;
        }
        PokerSell sell = PokerHelper.checkPokerType(toPokers(cards));
        if (sell.getSellType() == SellType.ILLEGAL) {
            return false;
        }
        if (lastPlay != null) {
            PokerSell lastSell = PokerHelper.checkPokerType(toPokers(lastPlay));
            if (!beats(lastSell, sell)) {
                return false;
            }
        }
        removeCards(position, cards);
        played[position].add(cards.clone());
        playedCount[position] += cards.length;
        if (lastPlay == null) {
            // A fresh lead starts a new trick, so the table clears first.
            trickActions.clear();
            trickSeats.clear();
        }
        lastPlay = cards.clone();
        lastPlayPos = position;
        passStreak = 0;
        actionSeq.add(cards.clone());
        trickActions.add(cards.clone());
        trickSeats.add(position);
        lastMovePerSeat[position] = cards.clone();
        if (isBomb(sell.getSellType())) {
            bombNum++;
        }
        if (hands[position].length == 0) {
            phase = Phase.OVER;
            winnerPos = position;
            return true;
        }
        currentPos = nextSeat(position);
        return true;
    }

    /**
     * Damages a partner's hold: when a farmer plays, its farmer partner may choose
     * not to beat it. Exposed so the hint can follow the same cooperative rule.
     */
    public static boolean sameTeam(int a, int b, int landlordPos) {
        return a != landlordPos && b != landlordPos;
    }

    /** True when the selection is a legal reply to whatever sits on the table. */
    public boolean canBeatTable(int position, int[] cards) {
        if (cards == null || cards.length == 0) {
            return false;
        }
        if (!containsAll(hands[position], cards)) {
            return false;
        }
        PokerSell sell = PokerHelper.checkPokerType(toPokers(cards));
        if (sell.getSellType() == SellType.ILLEGAL) {
            return false;
        }
        if (lastPlay == null) {
            return true;
        }
        return beats(PokerHelper.checkPokerType(toPokers(lastPlay)), sell);
    }

    /** A seat passes; when both opponents pass the lead resets. */
    public boolean pass(int position) {
        if (phase != Phase.PLAYING || position != currentPos) {
            return false;
        }
        if (lastPlay == null) {
            // Leading player cannot pass.
            return false;
        }
        passStreak++;
        played[position].add(new int[0]);
        actionSeq.add(new int[0]);
        trickActions.add(new int[0]);
        trickSeats.add(position);
        currentPos = nextSeat(position);
        if (currentPos == lastPlayPos) {
            // Round came back to whoever led: the table clears for a new trick.
            lastPlay = null;
            lastPlayPos = -1;
            passStreak = 0;
        }
        return true;
    }

    /** True while a fresh trick starts, i.e. the seat to move leads freely. */
    public boolean isLeading() {
        return lastPlay == null;
    }

    /** Actions of the trick on the table: empty arrays are passes. */
    public List<int[]> trickActions() {
        return Collections.unmodifiableList(trickActions);
    }

    public List<Integer> trickSeats() {
        return Collections.unmodifiableList(trickSeats);
    }

    private boolean beats(PokerSell lastSell, PokerSell candidate) {
        if (candidate.getSellType() == SellType.KING_BOMB) {
            return lastSell.getSellType() != SellType.KING_BOMB;
        }
        if (candidate.getSellType() == SellType.BOMB) {
            if (lastSell.getSellType() == SellType.KING_BOMB) {
                return false;
            }
            if (lastSell.getSellType() == SellType.BOMB) {
                return candidate.getScore() > lastSell.getScore();
            }
            return true;
        }
        if (lastSell.getSellType() == SellType.BOMB
                || lastSell.getSellType() == SellType.KING_BOMB) {
            return false;
        }
        if (candidate.getSellType() != lastSell.getSellType()) {
            return false;
        }
        if (candidate.getSellPokers().size() != lastSell.getSellPokers().size()) {
            return false;
        }
        return candidate.getScore() > lastSell.getScore();
    }

    private static boolean isBomb(SellType type) {
        return type == SellType.BOMB || type == SellType.KING_BOMB;
    }

    // ------------------------------------------------------------- helpers

    public static int nextSeat(int position) {
        return (position + 1) % 3;
    }

    private void removeCards(int position, int[] cards) {
        int[] hand = hands[position];
        boolean[] consumed = new boolean[cards.length];
        int[] next = new int[hand.length - cards.length];
        int out = 0;
        for (int card : hand) {
            boolean used = false;
            for (int i = 0; i < cards.length; i++) {
                if (!consumed[i] && cards[i] == card) {
                    consumed[i] = true;
                    used = true;
                    break;
                }
            }
            if (!used && out < next.length) {
                next[out++] = card;
            }
        }
        hands[position] = next;
    }

    private static boolean containsAll(int[] hand, int[] cards) {
        int[] copy = hand.clone();
        for (int card : cards) {
            boolean found = false;
            for (int i = 0; i < copy.length; i++) {
                if (copy[i] == card) {
                    copy[i] = -1;
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    /** DouZero id -> ratel poker level (3..14 same, 17->15, 20->16, 30->17). */
    public static int ratelLevel(int id) {
        if (id == 17) {
            return 15;
        }
        if (id == 20) {
            return 16;
        }
        if (id == 30) {
            return 17;
        }
        return id;
    }

    /** Total ordering used for sorting and comparisons (2 biggest, jokers above). */
    public static int rank(int id) {
        return ratelLevel(id);
    }

    public static List<Poker> toPokers(int[] ids) {
        List<Poker> list = new ArrayList<Poker>(ids == null ? 0 : ids.length);
        if (ids == null) {
            return list;
        }
        for (int id : ids) {
            if (id < 0) {
                continue;
            }
            PokerLevel level = PokerLevel.parseByLevel(ratelLevel(id));
            PokerType type = id >= 20 ? PokerType.BLANK
                    : PokerType.values()[1 + (id % 4)];
            list.add(new Poker(level, type));
        }
        return list;
    }

    public static int[] toIds(List<Poker> pokers) {
        int[] ids = new int[pokers.size()];
        for (int i = 0; i < pokers.size(); i++) {
            ids[i] = toId(pokers.get(i));
        }
        return ids;
    }

    public static int toId(Poker poker) {
        int level = poker.getLevel().getLevel();
        if (level == 15) {
            return 17;
        }
        if (level == 16) {
            return 20;
        }
        if (level == 17) {
            return 30;
        }
        return level;
    }
}
