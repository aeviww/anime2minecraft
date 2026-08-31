package dev.mashiro.yozora.render.controls;

public enum ControlAction {
	PREVIOUS,
	BACK,
	PLAY,
	FORWARD,
	NEXT,
	VOLUME_DOWN,
	VOLUME_UP,
	STOP;

	public static final ControlAction[] ORDER = {
			PREVIOUS,
			BACK,
			PLAY,
			FORWARD,
			NEXT,
			VOLUME_DOWN,
			VOLUME_UP,
			STOP
	};
}
