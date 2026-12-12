/*
 * Ported from https://github.com/ainilili/ratel (Apache License 2.0).
 * Copyright (C) nico and the ratel contributors.
 * Modified for the Mini Games collection: package renamed, Android-friendly,
 * kept free of the original client/server layer.
 */
package com.pure2048.games.ddz;

/**
 * Poker type Spade、 Heart、 Diamond、 Club
 *
 * @author nico
 */
public enum PokerType {

	BLANK(" "),

	DIAMOND("♦"),

	CLUB("♣"),

	SPADE("♠"),

	HEART("♥");

	private final String name;

	PokerType(String name) {
		this.name = name;
	}

	public final String getName() {
		return name;
	}
}
