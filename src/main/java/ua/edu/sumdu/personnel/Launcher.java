package ua.edu.sumdu.personnel;

/** Separate launcher permits java -jar without the JavaFX module-path launcher check. */
public final class Launcher {
    private Launcher() { }
    public static void main(String[] args) { PersonnelApplication.main(args); }
}
