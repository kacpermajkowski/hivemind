package com.example.hivemind.network;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

public class StateData {
	public boolean active;
	public String controllerId;
	public String controllerName;

	public StateData() {
	}

	public StateData(boolean active, String controllerId, String controllerName) {
		this.active = active;
		this.controllerId = controllerId != null ? controllerId : "";
		this.controllerName = controllerName != null ? controllerName : "";
	}

	public void write(DataOutputStream out) throws IOException {
		out.writeBoolean(active);
		out.writeUTF(controllerId != null ? controllerId : "");
		out.writeUTF(controllerName != null ? controllerName : "");
	}

	public static StateData read(DataInputStream in) throws IOException {
		StateData data = new StateData();
		data.active = in.readBoolean();
		data.controllerId = in.readUTF();
		data.controllerName = in.readUTF();
		return data;
	}
}
