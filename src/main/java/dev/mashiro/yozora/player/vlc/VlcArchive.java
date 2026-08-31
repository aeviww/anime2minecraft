package dev.mashiro.yozora.player.vlc;

import dev.mashiro.yozora.YozoraClient;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class VlcArchive {
	private static final int BREATHE_EVERY = 64;

	private VlcArchive() {
	}

	public static Path unpack(Path archive, VlcState state) throws Exception {
		Path staging = VlcPlatform.staging();
		VlcFiles.deleteTree(staging);
		Files.createDirectories(staging);

		try (ZipFile zip = new ZipFile(archive.toFile())) {
			List<? extends ZipEntry> entries = zip.stream().toList();
			int total = Math.max(entries.size(), 1);
			int done = 0;
			for (ZipEntry entry : entries) {
				done++;
				state.progress((float) done / (float) total);
				if (done % BREATHE_EVERY == 0) {
					VlcThrottle.breathe(2L);
				}
				String relative = relative(entry.getName());
				if (relative.isEmpty()) {
					continue;
				}
				Path target = staging.resolve(relative).normalize();
				if (!target.startsWith(staging)) {
					continue;
				}
				if (entry.isDirectory()) {
					Files.createDirectories(target);
					continue;
				}
				Files.createDirectories(target.getParent());
				try (InputStream input = zip.getInputStream(entry)) {
					Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
		if (!VlcInstallation.installedAt(staging)) {
			VlcFiles.deleteTree(staging);
			throw new IllegalStateException("в архиве не оказалось libvlc.dll");
		}
		return staging;
	}

	public static Path publish(Path staging) throws Exception {
		Path root = VlcPlatform.root();
		VlcFiles.deleteTree(root);
		Files.createDirectories(root.getParent());
		try {
			Files.move(staging, root, StandardCopyOption.ATOMIC_MOVE);
		} catch (Exception ignored) {
			YozoraClient.LOGGER.info("vlc: перенос пофайлово");
			VlcFiles.copyTree(staging, root);
			VlcFiles.deleteTree(staging);
		}
		return root;
	}

	private static String relative(String name) {
		String clean = name.replace('\\', '/');
		int slash = clean.indexOf('/');
		return slash < 0 ? "" : clean.substring(slash + 1);
	}
}
