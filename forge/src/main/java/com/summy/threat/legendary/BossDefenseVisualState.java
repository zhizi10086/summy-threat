package com.summy.threat.legendary;

/** 守御和回生的表现库存。独立于其它抗性的层数位，可原样同步 64 层。 */
public final class BossDefenseVisualState {
	private static final int STOCK_SHIFT = 10;
	private static final int STOCK_MASK = 0x7F;
	private static final int REDUCING = 1 << 8;

	private BossDefenseVisualState() {
	}

	public static int encodeCharges(int count, boolean reducing) {
		return (count & STOCK_MASK) << STOCK_SHIFT | (reducing ? REDUCING : 0);
	}

	static int charges(int flags) {
		return flags >>> STOCK_SHIFT & STOCK_MASK;
	}

	static boolean reducing(int flags) {
		return (flags & REDUCING) != 0;
	}

	static boolean numbered(int count, int individualLimit) {
		return count > individualLimit;
	}

	static int tokens(int count, int individualLimit) {
		return numbered(count, individualLimit) ? 1 : count;
	}
}
