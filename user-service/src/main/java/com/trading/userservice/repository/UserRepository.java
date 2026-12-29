package com.trading.userservice.repository;

import com.trading.userservice.entity.Users;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UserRepository extends JpaRepository<Users, String> {

    boolean existsByEmail(String email);

    Optional<Users> findByEmail(String email);
}