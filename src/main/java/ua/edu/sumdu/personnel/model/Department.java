package ua.edu.sumdu.personnel.model;

/** Immutable department record; id=0 denotes an unsaved form. */
public record Department(long id, String name, String location) {
    @Override public String toString() { return name; }
}
