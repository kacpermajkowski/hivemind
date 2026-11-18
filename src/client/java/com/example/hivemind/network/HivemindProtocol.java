package com.example.hivemind.network;

import net.fabricmc.loader.api.FabricLoader;

public class HivemindProtocol {
	public static final int DEFAULT_PORT = 25542;

	public static final int CURRENT_PROTOCOL_VERSION = 2;

	public static final byte PACKET_CLIENT_HELLO = 1;
	public static final byte PACKET_STATE_CHANGE = 2;
	public static final byte PACKET_INPUT = 3;
	public static final byte PACKET_HEARTBEAT = 4;
	public static final byte PACKET_SERVER_HELLO = 5;

	public enum VersionRelation {
		OLDER,
		NEWER,
		EQUAL
	}

	public static String getModVersion() {
		try {
			return FabricLoader.getInstance()
					.getModContainer("hivemind")
					.map(c -> c.getMetadata().getVersion().getFriendlyString())
					.orElse("1.0.0");
		} catch (Throwable t) {
			return "1.0.0";
		}
	}

	/**
	 * Compares version string v1 against v2.
	 * Returns:
	 * - NEWER if v1 is newer than v2
	 * - OLDER if v1 is older than v2
	 * - EQUAL if they match
	 */
	public static VersionRelation compareVersions(String v1, String v2) {
		if (v1 == null) v1 = "0.0.0";
		if (v2 == null) v2 = "0.0.0";

		v1 = v1.trim();
		v2 = v2.trim();
		if (v1.startsWith("v") || v1.startsWith("V")) v1 = v1.substring(1);
		if (v2.startsWith("v") || v2.startsWith("V")) v2 = v2.substring(1);

		// Strip SemVer build metadata (+...)
		int plus1 = v1.indexOf('+');
		if (plus1 != -1) v1 = v1.substring(0, plus1);
		int plus2 = v2.indexOf('+');
		if (plus2 != -1) v2 = v2.substring(0, plus2);

		String[] parts1 = v1.split("[.\\-_]");
		String[] parts2 = v2.split("[.\\-_]");
		int length = Math.max(parts1.length, parts2.length);

		for (int i = 0; i < length; i++) {
			int num1 = 0;
			int num2 = 0;
			if (i < parts1.length) {
				try {
					num1 = Integer.parseInt(parts1[i]);
				} catch (NumberFormatException ignored) {
				}
			}
			if (i < parts2.length) {
				try {
					num2 = Integer.parseInt(parts2[i]);
				} catch (NumberFormatException ignored) {
				}
			}
			if (num1 < num2) {
				return VersionRelation.OLDER;
			} else if (num1 > num2) {
				return VersionRelation.NEWER;
			}
		}
		return VersionRelation.EQUAL;
	}
}
