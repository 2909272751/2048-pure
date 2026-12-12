/*
 * Ported from https://github.com/ainilili/ratel (Apache License 2.0).
 * Copyright (C) nico and the ratel contributors.
 * Modified for the Mini Games collection: package renamed, Android-friendly,
 * kept free of the original client/server layer.
 */
package com.pure2048.games.ddz;

import com.pure2048.games.ddz.SellType;
import com.pure2048.games.ddz.PokerHelper;

import java.util.List;

public class PokerSell {

	private int score;

	private SellType sellType;

	private List<Poker> sellPokers;

	private int coreLevel;

	public PokerSell(SellType sellType, List<Poker> sellPokers, int coreLevel) {
		this.score = PokerHelper.parseScore(sellType, coreLevel);
		this.sellType = sellType;
		this.sellPokers = sellPokers;
		this.coreLevel = coreLevel;
	}

	public final int getCoreLevel() {
		return coreLevel;
	}

	public final void setCoreLevel(int coreLevel) {
		this.coreLevel = coreLevel;
	}

	public final int getScore() {
		return score;
	}

	public final void setScore(int score) {
		this.score = score;
	}

	public final SellType getSellType() {
		return sellType;
	}

	public final void setSellType(SellType sellType) {
		this.sellType = sellType;
	}

	public final List<Poker> getSellPokers() {
		return sellPokers;
	}

	public final void setSellPokers(List<Poker> sellPokers) {
		this.sellPokers = sellPokers;
	}

	@Override
	public String toString() {
		return sellType + "\t| " + score + "\t|" + sellPokers;
	}

}
