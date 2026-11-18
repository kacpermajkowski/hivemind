package com.example.hivemind;

import com.example.hivemind.network.HivemindProtocol;
import com.example.hivemind.network.InputData;
import com.example.hivemind.network.StateData;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class HivemindProtocolTest {

	@Test
	public void testInputDataSerialization() throws IOException {
		InputData original = new InputData(
				42L,
				"controller-123",
				true,  // forward
				false, // backward
				true,  // left
				false, // right
				true,  // jump
				false, // shift
				true,  // sprint
				135.5f, // yaw
				-22.3f, // pitch
				true,  // attackDown
				false, // attackClick
				false, // useDown
				true,  // useClick
				4,     // selectedSlot
				100.5, // posX
				64.0,  // posY
				-200.25, // posZ
				0.15,  // motionX
				-0.07, // motionY
				0.22,  // motionZ
				true   // onGround
		);

		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		DataOutputStream out = new DataOutputStream(baos);
		original.write(out);
		out.flush();

		ByteArrayInputStream bais = new ByteArrayInputStream(baos.toByteArray());
		DataInputStream in = new DataInputStream(bais);
		InputData deserialized = InputData.read(in);

		Assertions.assertEquals(original.sequence, deserialized.sequence);
		Assertions.assertEquals(original.controllerId, deserialized.controllerId);
		Assertions.assertEquals(original.forward, deserialized.forward);
		Assertions.assertEquals(original.backward, deserialized.backward);
		Assertions.assertEquals(original.left, deserialized.left);
		Assertions.assertEquals(original.right, deserialized.right);
		Assertions.assertEquals(original.jump, deserialized.jump);
		Assertions.assertEquals(original.shift, deserialized.shift);
		Assertions.assertEquals(original.sprint, deserialized.sprint);
		Assertions.assertEquals(original.yaw, deserialized.yaw, 0.001f);
		Assertions.assertEquals(original.pitch, deserialized.pitch, 0.001f);
		Assertions.assertEquals(original.attackDown, deserialized.attackDown);
		Assertions.assertEquals(original.attackClick, deserialized.attackClick);
		Assertions.assertEquals(original.useDown, deserialized.useDown);
		Assertions.assertEquals(original.useClick, deserialized.useClick);
		Assertions.assertEquals(original.selectedSlot, deserialized.selectedSlot);
		Assertions.assertEquals(original.posX, deserialized.posX, 0.0001);
		Assertions.assertEquals(original.posY, deserialized.posY, 0.0001);
		Assertions.assertEquals(original.posZ, deserialized.posZ, 0.0001);
		Assertions.assertEquals(original.motionX, deserialized.motionX, 0.0001);
		Assertions.assertEquals(original.motionY, deserialized.motionY, 0.0001);
		Assertions.assertEquals(original.motionZ, deserialized.motionZ, 0.0001);
		Assertions.assertEquals(original.onGround, deserialized.onGround);
	}

	@Test
	public void testStateDataSerialization() throws IOException {
		StateData original = new StateData(true, "client-abc", "Steve");

		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		DataOutputStream out = new DataOutputStream(baos);
		original.write(out);
		out.flush();

		ByteArrayInputStream bais = new ByteArrayInputStream(baos.toByteArray());
		DataInputStream in = new DataInputStream(bais);
		StateData deserialized = StateData.read(in);

		Assertions.assertTrue(deserialized.active);
		Assertions.assertEquals("client-abc", deserialized.controllerId);
		Assertions.assertEquals("Steve", deserialized.controllerName);
	}

	@Test
	public void testSocketLoopbackCommunication() throws Exception {
		try (ServerSocket serverSocket = new ServerSocket(0)) {
			int testPort = serverSocket.getLocalPort();
			CountDownLatch receivedLatch = new CountDownLatch(1);
			AtomicReference<InputData> receivedData = new AtomicReference<>();

			Thread serverThread = new Thread(() -> {
				try (Socket accepted = serverSocket.accept();
				     DataInputStream in = new DataInputStream(accepted.getInputStream())) {
					byte opcode = in.readByte();
					if (opcode == HivemindProtocol.PACKET_INPUT) {
						receivedData.set(InputData.read(in));
						receivedLatch.countDown();
					}
				} catch (IOException e) {
					e.printStackTrace();
				}
			});
			serverThread.setDaemon(true);
			serverThread.start();

			try (Socket clientSocket = new Socket("127.0.0.1", testPort);
			     DataOutputStream out = new DataOutputStream(clientSocket.getOutputStream())) {
				out.writeByte(HivemindProtocol.PACKET_INPUT);
				InputData data = new InputData(
						100L,
						"ctrl-1",
						true, false, false, false, true, false, false,
						90f, 0f,
						true, false, false, false,
						2,
						10.0, 65.0, 20.0,
						0.0, 0.0, 0.0,
						true
				);
				data.write(out);
				out.flush();
			}

			boolean received = receivedLatch.await(5, TimeUnit.SECONDS);
			Assertions.assertTrue(received, "Server should receive input packet from client");
			Assertions.assertNotNull(receivedData.get());
			Assertions.assertEquals(100L, receivedData.get().sequence);
			Assertions.assertEquals("ctrl-1", receivedData.get().controllerId);
			Assertions.assertTrue(receivedData.get().forward);
			Assertions.assertTrue(receivedData.get().jump);
			Assertions.assertTrue(receivedData.get().attackDown);
			Assertions.assertEquals(2, receivedData.get().selectedSlot);
			Assertions.assertEquals(10.0, receivedData.get().posX, 0.0001);
		}
	}

	@Test
	public void testVersionComparison() {
		// Newer comparisons
		Assertions.assertEquals(HivemindProtocol.VersionRelation.NEWER, HivemindProtocol.compareVersions("1.1.0", "1.0.0"));
		Assertions.assertEquals(HivemindProtocol.VersionRelation.NEWER, HivemindProtocol.compareVersions("2.0.0", "1.9.9"));
		Assertions.assertEquals(HivemindProtocol.VersionRelation.NEWER, HivemindProtocol.compareVersions("1.0.1", "1.0.0"));
		Assertions.assertEquals(HivemindProtocol.VersionRelation.NEWER, HivemindProtocol.compareVersions("v1.2.0", "1.1.0"));

		// Older comparisons
		Assertions.assertEquals(HivemindProtocol.VersionRelation.OLDER, HivemindProtocol.compareVersions("1.0.0", "1.1.0"));
		Assertions.assertEquals(HivemindProtocol.VersionRelation.OLDER, HivemindProtocol.compareVersions("0.9.0", "1.0.0"));
		Assertions.assertEquals(HivemindProtocol.VersionRelation.OLDER, HivemindProtocol.compareVersions("1.0.0", "2.0.0"));

		// Equal comparisons
		Assertions.assertEquals(HivemindProtocol.VersionRelation.EQUAL, HivemindProtocol.compareVersions("1.0.0", "1.0.0"));
		Assertions.assertEquals(HivemindProtocol.VersionRelation.EQUAL, HivemindProtocol.compareVersions("v1.0.0", "1.0.0"));
		Assertions.assertEquals(HivemindProtocol.VersionRelation.EQUAL, HivemindProtocol.compareVersions("1.0.0+26.2", "1.0.0"));
	}

	@Test
	public void testServerHelloHandshake() throws Exception {
		try (ServerSocket serverSocket = new ServerSocket(0)) {
			int testPort = serverSocket.getLocalPort();
			CountDownLatch handshakeLatch = new CountDownLatch(1);
			AtomicReference<String> receivedServerVersion = new AtomicReference<>();
			AtomicReference<Integer> receivedServerProtocol = new AtomicReference<>();

			Thread serverThread = new Thread(() -> {
				try (Socket accepted = serverSocket.accept();
				     DataOutputStream out = new DataOutputStream(accepted.getOutputStream());
				     DataInputStream in = new DataInputStream(accepted.getInputStream())) {
					// Server sends hello first
					out.writeByte(HivemindProtocol.PACKET_SERVER_HELLO);
					out.writeInt(2);
					out.writeUTF("1.2.0");
					out.flush();

					// Server receives client hello
					byte clientOp = in.readByte();
					if (clientOp == HivemindProtocol.PACKET_CLIENT_HELLO) {
						int proto = in.readInt();
						String ver = in.readUTF();
						String id = in.readUTF();
						String name = in.readUTF();
						handshakeLatch.countDown();
					}
				} catch (IOException e) {
					e.printStackTrace();
				}
			});
			serverThread.setDaemon(true);
			serverThread.start();

			try (Socket clientSocket = new Socket("127.0.0.1", testPort);
			     DataOutputStream out = new DataOutputStream(clientSocket.getOutputStream());
			     DataInputStream in = new DataInputStream(clientSocket.getInputStream())) {
				// Client receives server hello
				byte op = in.readByte();
				Assertions.assertEquals(HivemindProtocol.PACKET_SERVER_HELLO, op);
				receivedServerProtocol.set(in.readInt());
				receivedServerVersion.set(in.readUTF());

				// Client sends client hello
				out.writeByte(HivemindProtocol.PACKET_CLIENT_HELLO);
				out.writeInt(HivemindProtocol.CURRENT_PROTOCOL_VERSION);
				out.writeUTF("1.0.0");
				out.writeUTF("client-1");
				out.writeUTF("Player1");
				out.flush();
			}

			boolean completed = handshakeLatch.await(5, TimeUnit.SECONDS);
			Assertions.assertTrue(completed);
			Assertions.assertEquals("1.2.0", receivedServerVersion.get());
			Assertions.assertEquals(2, receivedServerProtocol.get());

			// Recognize that server is NEWER
			HivemindProtocol.VersionRelation relation = HivemindProtocol.compareVersions(receivedServerVersion.get(), "1.0.0");
			Assertions.assertEquals(HivemindProtocol.VersionRelation.NEWER, relation);
		}
	}
}
