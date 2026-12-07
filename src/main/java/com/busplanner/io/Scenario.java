package com.busplanner.io;

import com.busplanner.model.Network;
import com.busplanner.model.Request;
import com.busplanner.sim.Event;

import java.util.ArrayList;
import java.util.List;

/** Một kịch bản đầy đủ: mạng lưới + lô yêu cầu + danh sách sự kiện động. */
public class Scenario {
    public final String name;
    public final Network network;
    public final List<Request> requests = new ArrayList<>();
    public final List<Event> events = new ArrayList<>();

    public Scenario(String name, Network network) {
        this.name = name;
        this.network = network;
    }
}
