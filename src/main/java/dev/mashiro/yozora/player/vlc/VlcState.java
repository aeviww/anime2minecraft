package dev.mashiro.yozora.player.vlc;

public final class VlcState {
	private volatile VlcStatus status = VlcStatus.IDLE;
	private volatile String message = "";
	private volatile float progress;

	public VlcStatus status() {
		return status;
	}

	public String message() {
		return message == null ? "" : message;
	}

	public float progress() {
		return progress;
	}

	public void set(VlcStatus next, String text) {
		status = next;
		message = text == null ? "" : text;
	}

	public void reset() {
		status = VlcStatus.IDLE;
		message = "";
		progress = 0f;
	}

	public void progress(float value) {
		progress = Math.clamp(value, 0f, 1f);
	}

	public boolean busy() {
		return status == VlcStatus.CHECKING || status == VlcStatus.DOWNLOADING || status == VlcStatus.EXTRACTING;
	}

	public boolean ready() {
		return status == VlcStatus.READY;
	}

	public int percent() {
		return Math.round(progress * 100f);
	}

	public String text() {
		return switch (status) {
			case CHECKING -> "проверяю библиотеку видео…";
			case DOWNLOADING -> "качаю библиотеку видео - " + percent() + "%";
			case EXTRACTING -> "распаковываю библиотеку видео - " + percent() + "%";
			case READY -> "библиотека видео готова";
			case FAILED -> "не удалось скачать библиотеку: " + message();
			case UNSUPPORTED -> "автозагрузка недоступна: " + message();
			case IDLE -> message();
		};
	}
}
