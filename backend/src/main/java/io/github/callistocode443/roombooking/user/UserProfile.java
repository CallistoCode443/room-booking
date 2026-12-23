package io.github.callistocode443.roombooking.user;

public record UserProfile(long id, String email, String firstName, String lastName, Role role) {
}
