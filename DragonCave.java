import java.util.Random;
import java.util.Scanner;

/**
 * Dragon Cave — a text-based adventure on a 4x4 grid.
 *
 * Design notes:
 *  - All state lives on an instance; there is no global mutable static state.
 *  - The cave is a single contiguous byte[16] grid (row * SIDE + col) rather
 *    than a String[][], removing per-cell object indirection.
 *  - Movement and turning are parametric (delta vectors + bitmask rotation)
 *    instead of four copy-pasted direction blocks.
 *  - Feature placement is collision-free, so no pit/dragon can be overwritten.
 */
public final class DragonCave {

    private static final int SIDE = 4;
    private static final int CELLS = SIDE * SIDE;

    // Cell contents.
    private static final byte EMPTY  = 0;
    private static final byte PIT    = 1;
    private static final byte DRAGON = 2;
    private static final byte GOLD   = 3;

    // Directions, ordered so a right turn is (dir + 1) & 3.
    private static final int EAST = 0, SOUTH = 1, WEST = 2, NORTH = 3;
    private static final String[] DIR_NAME = {"EAST", "SOUTH", "WEST", "NORTH"};
    private static final int[] DR = {0, 1, 0, -1};
    private static final int[] DC = {1, 0, -1, 0};

    private final byte[] grid = new byte[CELLS];
    private final Random rng;

    private int row, col;          // current position
    private final int startRow, startCol;
    private int facing = EAST;

    private boolean dragonAlive = true;
    private boolean goldTaken = false;
    private boolean arrowReady = true;

    DragonCave(Random rng) {
        this.rng = rng;
        // Reserve six distinct cells: entrance, dragon, gold, and three pits.
        int[] slots = pickDistinct(6);
        int entrance = slots[0];
        grid[slots[1]] = DRAGON;
        grid[slots[2]] = GOLD;
        grid[slots[3]] = PIT;
        grid[slots[4]] = PIT;
        grid[slots[5]] = PIT;
        startRow = entrance / SIDE;
        startCol = entrance % SIDE;
        row = startRow;
        col = startCol;
    }

    /** Returns {@code count} distinct cell indices in [0, CELLS) via partial Fisher–Yates. */
    private int[] pickDistinct(int count) {
        int[] pool = new int[CELLS];
        for (int i = 0; i < CELLS; i++) {
            pool[i] = i;
        }
        for (int i = 0; i < count; i++) {
            int j = i + rng.nextInt(CELLS - i);
            int t = pool[i];
            pool[i] = pool[j];
            pool[j] = t;
        }
        int[] out = new int[count];
        System.arraycopy(pool, 0, out, 0, count);
        return out;
    }

    public static void main(String[] args) {
        printIntro();
        DragonCave game = new DragonCave(new Random());
        try (Scanner in = new Scanner(System.in)) {
            game.run(in);
        }
    }

    private static void printIntro() {
        System.out.println("Welcome to Dragon Cave!");
        System.out.println("Try to find the gold and return here to climb back out.");
        System.out.println("You have 1 arrow that you can shoot.");
        System.out.println("Try the following commands.");
        System.out.println("Move (F)orward, Turn (L)eft, Turn (R)ight,");
        System.out.println("(G)rab the gold, (S)hoot the arrow, (C)limb out,");
        System.out.println("(Q)uit the game, Use (X) to cheat.");
    }

    private void run(Scanner in) {
        boolean running = true;
        while (running) {
            System.out.println("\nYou are facing " + DIR_NAME[facing]);
            System.out.print("Enter Command: ");
            if (!in.hasNext()) {
                break; // EOF — nothing left to read.
            }
            String cmd = in.next();
            if (cmd.length() != 1) {
                continue; // Commands are single letters; ignore anything else.
            }
            switch (Character.toUpperCase(cmd.charAt(0))) {
                case 'X' -> { printMap(); System.out.println("CHEAT: You are in: (" + row + "," + col + ")"); perceive(); }
                case 'S' -> shoot();
                case 'L' -> { facing = (facing + 3) & 3; perceive(); }
                case 'R' -> { facing = (facing + 1) & 3; perceive(); }
                case 'G' -> { grabGold(); perceive(); }
                case 'F' -> running = forward();
                case 'C' -> running = climb();
                case 'Q' -> { System.out.println("You quit! See you soon!"); running = false; }
                default  -> { /* Unknown command: ignore silently. */ }
            }
        }
    }

    /** Attempts to move forward; returns false when the move ends the game. */
    private boolean forward() {
        int nr = row + DR[facing];
        int nc = col + DC[facing];
        if (nr < 0 || nr >= SIDE || nc < 0 || nc >= SIDE) {
            System.out.println("You bumped into the wall.");
            System.out.println("You're into the same room. Please change your direction.");
            perceive();
            return true;
        }
        row = nr;
        col = nc;
        switch (grid[idx()]) {
            case PIT -> {
                System.out.println("You fall into a pit!!!");
                System.out.println("You Die !!!");
                return false;
            }
            case DRAGON -> {
                System.out.println("The dragon eats you!!!");
                System.out.println("You Die !!!");
                return false;
            }
            case GOLD -> {
                System.out.println("You walk into the next room.");
                System.out.println("The room is glittering!");
                perceive();
            }
            default -> {
                System.out.println("You walk into the next room.");
                perceive();
            }
        }
        return true;
    }

    /** Handles the climb-out command; returns false when the player has won. */
    private boolean climb() {
        boolean atEntrance = (row == startRow && col == startCol);
        if (!atEntrance) {
            System.out.println("Nothing happens.");
            return true;
        }
        if (!dragonAlive && goldTaken) {
            System.out.println("You escape the cave!!!");
            System.out.println("!!!!! You Win !!!!!");
            return false;
        }
        System.out.println("You escape the cave!!!");
        if (dragonAlive && !goldTaken) {
            System.out.println("But you still need to kill the dragon and grab the gold!");
        } else if (dragonAlive) {
            System.out.println("You still need to kill the dragon!");
        } else {
            System.out.println("You still need to grab the gold!");
        }
        return true;
    }

    private void grabGold() {
        if (goldTaken) {
            System.out.println("You already have the Gold!!!");
            return;
        }
        if (grid[idx()] == GOLD) {
            System.out.println("You got the gold !!!");
            goldTaken = true;
            grid[idx()] = EMPTY;
        }
    }

    /** Fires the single arrow in a straight line along the facing direction. */
    private void shoot() {
        if (!arrowReady) {
            System.out.println(dragonAlive ? "You don't have any arrow left!\n"
                                           : "You already killed dragon!!\n");
            return;
        }
        if (!dragonAlive) {
            System.out.println("You already killed dragon!!\n");
            return;
        }
        arrowReady = false;
        int r = row, c = col;
        while (true) {
            r += DR[facing];
            c += DC[facing];
            if (r < 0 || r >= SIDE || c < 0 || c >= SIDE) {
                break;
            }
            if (grid[r * SIDE + c] == DRAGON) {
                System.out.println("You hear a giant roar in the distance!!!");
                dragonAlive = false;
                grid[r * SIDE + c] = EMPTY;
                return;
            }
        }
        System.out.println("You hear a thud in the distance.");
    }

    /** Prints breeze/stench hints based on the four orthogonal in-bounds neighbors. */
    private void perceive() {
        boolean pit = false, dragon = false;
        for (int d = 0; d < 4; d++) {
            int nr = row + DR[d];
            int nc = col + DC[d];
            if (nr < 0 || nr >= SIDE || nc < 0 || nc >= SIDE) {
                continue;
            }
            byte cell = grid[nr * SIDE + nc];
            pit |= (cell == PIT);
            dragon |= (cell == DRAGON);
        }
        if (pit) {
            System.out.println("A damp breeze is in the air!");
        }
        if (dragon) {
            System.out.println("A foul stench is in the air!");
        }
    }

    private void printMap() {
        StringBuilder sb = new StringBuilder(CELLS * 4 + SIDE);
        for (int r = 0; r < SIDE; r++) {
            for (int c = 0; c < SIDE; c++) {
                sb.append(glyph(grid[r * SIDE + c])).append(' ');
            }
            sb.append('\n');
        }
        System.out.print(sb);
    }

    private static String glyph(byte cell) {
        return switch (cell) {
            case PIT -> ".P";
            case DRAGON -> ".D";
            case GOLD -> ".G";
            default -> ". ";
        };
    }

    private int idx() {
        return row * SIDE + col;
    }
}
