package com.busplanner.model;

/** Yêu cầu đi lại của một hành khách: từ origin đến dest, xuất phát không sớm hơn earliestDep. */
public final class Request {
    public final int id;
    public final String name;
    public final int origin, dest, earliestDep;

    public Request(int id, String name, int origin, int dest, int earliestDep) {
        this.id = id;
        this.name = name;
        this.origin = origin;
        this.dest = dest;
        this.earliestDep = earliestDep;
    }

    @Override public String toString() { return name; }
}
