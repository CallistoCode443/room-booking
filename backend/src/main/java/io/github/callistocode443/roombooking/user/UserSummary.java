package io.github.callistocode443.roombooking.user;

public record UserSummary(long id, String firstName, String lastName, String email, Role role, boolean active) {
}
