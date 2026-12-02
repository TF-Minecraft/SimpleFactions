package net.tfminecraft.simplefactions.database;

public class TimerData {
    public int time = 0;
    public int day = 0;
    /** When the last new day settled, in epoch milliseconds. Zero in files saved before new days followed the calendar. */
    public long lastNewDay = 0;
}
