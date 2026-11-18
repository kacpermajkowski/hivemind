package com.example.hivemind.network;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

public class InputData {
	public long sequence;
	public String controllerId;

	// Movement
	public boolean forward;
	public boolean backward;
	public boolean left;
	public boolean right;
	public boolean jump;
	public boolean shift;
	public boolean sprint;

	// Orientation
	public float yaw;
	public float pitch;

	// Attack, Place, Break
	public boolean attackDown;
	public boolean attackClick;
	public boolean useDown;
	public boolean useClick;

	// Hotbar
	public int selectedSlot;

	// Position & Velocity sync
	public double posX;
	public double posY;
	public double posZ;
	public double motionX;
	public double motionY;
	public double motionZ;
	public boolean onGround;

	public InputData() {
	}

	public InputData(
			long sequence,
			String controllerId,
			boolean forward,
			boolean backward,
			boolean left,
			boolean right,
			boolean jump,
			boolean shift,
			boolean sprint,
			float yaw,
			float pitch,
			boolean attackDown,
			boolean attackClick,
			boolean useDown,
			boolean useClick,
			int selectedSlot,
			double posX,
			double posY,
			double posZ,
			double motionX,
			double motionY,
			double motionZ,
			boolean onGround
	) {
		this.sequence = sequence;
		this.controllerId = controllerId;
		this.forward = forward;
		this.backward = backward;
		this.left = left;
		this.right = right;
		this.jump = jump;
		this.shift = shift;
		this.sprint = sprint;
		this.yaw = yaw;
		this.pitch = pitch;
		this.attackDown = attackDown;
		this.attackClick = attackClick;
		this.useDown = useDown;
		this.useClick = useClick;
		this.selectedSlot = selectedSlot;
		this.posX = posX;
		this.posY = posY;
		this.posZ = posZ;
		this.motionX = motionX;
		this.motionY = motionY;
		this.motionZ = motionZ;
		this.onGround = onGround;
	}

	public void write(DataOutputStream out) throws IOException {
		out.writeLong(sequence);
		out.writeUTF(controllerId != null ? controllerId : "");
		out.writeBoolean(forward);
		out.writeBoolean(backward);
		out.writeBoolean(left);
		out.writeBoolean(right);
		out.writeBoolean(jump);
		out.writeBoolean(shift);
		out.writeBoolean(sprint);
		out.writeFloat(yaw);
		out.writeFloat(pitch);
		out.writeBoolean(attackDown);
		out.writeBoolean(attackClick);
		out.writeBoolean(useDown);
		out.writeBoolean(useClick);
		out.writeInt(selectedSlot);
		out.writeDouble(posX);
		out.writeDouble(posY);
		out.writeDouble(posZ);
		out.writeDouble(motionX);
		out.writeDouble(motionY);
		out.writeDouble(motionZ);
		out.writeBoolean(onGround);
	}

	public static InputData read(DataInputStream in) throws IOException {
		InputData data = new InputData();
		data.sequence = in.readLong();
		data.controllerId = in.readUTF();
		data.forward = in.readBoolean();
		data.backward = in.readBoolean();
		data.left = in.readBoolean();
		data.right = in.readBoolean();
		data.jump = in.readBoolean();
		data.shift = in.readBoolean();
		data.sprint = in.readBoolean();
		data.yaw = in.readFloat();
		data.pitch = in.readFloat();
		data.attackDown = in.readBoolean();
		data.attackClick = in.readBoolean();
		data.useDown = in.readBoolean();
		data.useClick = in.readBoolean();
		data.selectedSlot = in.readInt();
		data.posX = in.readDouble();
		data.posY = in.readDouble();
		data.posZ = in.readDouble();
		data.motionX = in.readDouble();
		data.motionY = in.readDouble();
		data.motionZ = in.readDouble();
		data.onGround = in.readBoolean();
		return data;
	}
}
