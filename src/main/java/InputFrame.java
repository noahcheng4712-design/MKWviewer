public class InputFrame {
    // Changed these two from int to double
    public double x;
    public double y;

    public boolean isAccelerating; // A button
    public boolean isDrifting;     // B or R button
    public boolean isItem;         // L button
    public int trickType;          // 0=None, 1=Up, 2=Down, 3=Left, 4=Right

    // Update the constructor parameters to match
    public InputFrame(double x, double y, boolean acc, boolean drift, boolean item, int trickType) {
        this.x = x;
        this.y = y;
        this.isAccelerating = acc;
        this.isDrifting = drift;
        this.isItem = item;
        this.trickType = trickType;
    }
}