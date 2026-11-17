package com.example.hivemind.network;

public class HivemindProtocol {
	public static final int DEFAULT_PORT = 25542;

	public static final byte PACKET_CLIENT_HELLO = 1;
	public static final byte PACKET_STATE_CHANGE = 2;
	public static final byte PACKET_INPUT = 3;
	public static final byte PACKET_HEARTBEAT = 4;
}
