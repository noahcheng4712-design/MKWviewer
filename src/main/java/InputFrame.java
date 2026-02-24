public class InputFrame {
    public int x;
    public int y;
    public boolean isAccelerating; // A button
    public boolean isDrifting;     // B or R button
    public boolean isItem;         // L button
    public boolean isTrick;        // D-pad

    public InputFrame(int x, int y, boolean acc, boolean drift, boolean item, boolean trick) {
        this.x = x;
        this.y = y;
        this.isAccelerating = acc;
        this.isDrifting = drift;
        this.isItem = item;
        this.isTrick = trick;
    }
}