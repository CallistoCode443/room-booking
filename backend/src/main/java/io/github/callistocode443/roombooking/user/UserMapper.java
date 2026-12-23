package io.github.callistocode443.roombooking.user;

import org.mapstruct.Mapper;

@Mapper
interface UserMapper {
    UserProfile profile(User user);
}
