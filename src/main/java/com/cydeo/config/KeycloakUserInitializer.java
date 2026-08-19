package com.cydeo.config;

import com.cydeo.entity.Role;
import com.cydeo.entity.User;
import com.cydeo.enums.Gender;
import com.cydeo.repository.RoleRepository;
import com.cydeo.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

@Component
public class KeycloakUserInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(KeycloakUserInitializer.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;

    public KeycloakUserInitializer(UserRepository userRepository, RoleRepository roleRepository) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
    }

    private static class SeedUser {
        final String userName, firstName, lastName, phone, roleDescription;
        SeedUser(String userName, String firstName, String lastName, String phone, String roleDescription) {
            this.userName = userName;
            this.firstName = firstName;
            this.lastName = lastName;
            this.phone = phone;
            this.roleDescription = roleDescription;
        }
    }

    @Override
    public void run(String... args) {
        List<SeedUser> seeds = Arrays.asList(
                new SeedUser("ab@gmail.com",     "aaaaaaa", "bbbbbb",  "0000000000", "Employee"),
                new SeedUser("berat1@gmail.com", "Berat1",  "Erkul1",  "0000000001", "Admin"),
                new SeedUser("berat2@gmail.com", "Berat2",  "Erkul2",  "0000000002", "Manager"),
                new SeedUser("berat3@gmail.com", "Berat3",  "Erkul3",  "0000000003", "Employee")
        );

        for (SeedUser s : seeds) {
            if (userRepository.findByUserNameAndIsDeleted(s.userName, false).isPresent()) {
                continue;
            }
            Optional<Role> role = roleRepository.findByDescription(s.roleDescription);
            if (!role.isPresent()) {
                log.warn("Role '{}' not found, skipping seed user {}", s.roleDescription, s.userName);
                continue;
            }
            User u = new User();
            u.setFirstName(s.firstName);
            u.setLastName(s.lastName);
            u.setUserName(s.userName);
            u.setPassword("Abc1");
            u.setEnabled(true);
            u.setPhone(s.phone);
            u.setGender(Gender.MALE);
            u.setRole(role.get());
            userRepository.save(u);
            log.info("Seeded Keycloak user into DB: {}", s.userName);
        }
    }
}
