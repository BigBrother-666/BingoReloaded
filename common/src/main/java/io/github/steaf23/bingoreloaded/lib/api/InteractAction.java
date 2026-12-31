package io.github.steaf23.bingoreloaded.lib.api;

public record InteractAction(boolean leftClick, boolean rightClick, boolean air, boolean interactiveBlock) {
	public InteractAction(boolean leftClick, boolean rightClick, boolean air) {
		this(leftClick, rightClick, air, false);
	}
}
