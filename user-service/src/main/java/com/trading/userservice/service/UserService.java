package com.trading.userservice.service;

import com.trading.userservice.dto.AuthResponse;
import com.trading.userservice.dto.LoginRequest;
import com.trading.userservice.dto.RegisterRequest;
import com.trading.userservice.dto.UserResponse;
import com.trading.userservice.entity.Users;
import com.trading.userservice.repository.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final KafkaTemplate<String,Object> kafkaTemplate;
    private static final String USER_REGISTERED_TOPIC = "user.registered";

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.access-token.expiration}")
    private long accessTokenExpiration;

    @Value("${jwt.refresh-token.expiration}")
    private long refreshTokenExpiration;

    /*
    registeration of trader
     */

    public AuthResponse register(@Valid RegisterRequest request) {
        log.info("registering user with email: {}", request.getEmail());
        if(userRepository.existsByEmail(request.getEmail())) {
            throw new RuntimeException("User with email " + request.getEmail() + " already exists");
        }
        Users user = Users.builder()
                .email(request.getEmail())
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .password(passwordEncoder.encode(request.getPassword()))
                .balance(
                        request.getInitialDeposit()!= null ? request.getInitialDeposit() : BigDecimal.valueOf(10000)
                )// In a real application, make sure to hash the password
                .build();
        Users savedUser=userRepository.save(user);
        log.info("user registered successfully with ID: {}", savedUser.getId());

        //publish the registered Event to kafka topic
        Map<String,Object> userRegisteredEvent = new HashMap<>();
        userRegisteredEvent.put("userId", savedUser.getId());
        userRegisteredEvent.put("email", savedUser.getEmail());
        userRegisteredEvent.put("firstName", savedUser.getFirstName());
        userRegisteredEvent.put("lastName", savedUser.getLastName());
        userRegisteredEvent.put("walletBalance", savedUser.getBalance());
        kafkaTemplate.send(USER_REGISTERED_TOPIC,savedUser.getId(), userRegisteredEvent);
        String token=generateAccessToken(savedUser.getId(), savedUser.getEmail());
        String refreshToken=generateRefreshToken(savedUser.getId());


        return buildAuthResponse(savedUser, token, refreshToken);
    }
    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    //generate access token and refresh token
    private String generateAccessToken(String userId, String email) {
        return Jwts.builder()
                .subject(userId)
                .claim("email", email)
                .claim("type", "access")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + accessTokenExpiration))
                .signWith(getSigningKey())
                .compact();
    }

    private String generateRefreshToken(String userId) {
        return Jwts.builder()
                .subject(userId)
                .claim("type", "refresh")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + refreshTokenExpiration))
                .signWith(getSigningKey())
                .compact();
    }

    private AuthResponse buildAuthResponse(Users user, String accessToken, String refreshToken) {
        return AuthResponse.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .AccessToken(accessToken)
                .RefreshToken(refreshToken)
                .build();
    }
/*
    login of trader and token generation
*/
    public  AuthResponse login(@Valid LoginRequest request) {
        // Implementation for user login
        log.info("user loggin attempt with email: {}", request.getEmail());
        Users user= userRepository.findByEmail(request.getEmail())
                .orElseThrow(()->new RuntimeException("User with email " + request.getEmail() + " not found"));

        if(!passwordEncoder.matches(
                request.getPassword(), user.getPassword()
        )){
            throw new RuntimeException("Invalid credentials for email: " + request.getEmail());
        }
        log.info("User logged in successfully: {}", user.getId());
        String token=generateAccessToken(user.getId(), user.getEmail());
        String refreshToken=generateRefreshToken(user.getId());
        return buildAuthResponse(user, token, refreshToken);
    }

    /*
    getting user by id
    called by other services to get user details via feign (internal call)
     */
    public  UserResponse getUserById(String userId) {
        log.info("fetching user with ID: {}", userId);
        Users user=userRepository.findById(userId).orElseThrow(()->new RuntimeException("User with ID " + userId + " not found"));
        log.info("user fetched successfully with ID: {}", user.getId());
        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .balance(user.getBalance())
                .status(user.getStatus())
                .build();

    }


    /*
    add funds to wallet called on deposit
     */

    public  UserResponse addFunds(String userId, BigDecimal amount) {
        log.info("adding funds to user with ID: {}", userId);
        Users user=userRepository.findById(userId).orElseThrow(()->new RuntimeException("User with ID " + userId + " not found"));
        user.setBalance(user.getBalance().add(amount));
        Users updatedUser=userRepository.save(user);
        log.info("funds added successfully to user with ID: {}", updatedUser.getId());
        return UserResponse.builder()
                .id(updatedUser.getId())
                .email(updatedUser.getEmail())
                .firstName(updatedUser.getFirstName())
                .lastName(updatedUser.getLastName())
                .balance(updatedUser.getBalance())
                .status(updatedUser.getStatus())
                .build();
    }
/*
    Deduct funds from wallet called on buy order
 */

    public UserResponse deductFunds(String userId, BigDecimal amount) {
        log.info("deducting funds from user with ID: {}", userId);
        Users user=userRepository.findById(userId).orElseThrow(()-> new RuntimeException("User with ID " + userId + " not found"));
        if(user.getBalance().compareTo(amount)<0){
            throw new RuntimeException("Insufficient funds for user with ID " + userId);
        }
        user.setBalance(user.getBalance().subtract(amount));
        Users savedUser=userRepository.save(user);
        log.info("funds deducted successfully from user with ID: {}", savedUser.getId());
        return UserResponse.builder()
                .id(savedUser.getId())
                .email(savedUser.getEmail())
                .firstName(savedUser.getFirstName())
                .lastName(savedUser.getLastName())
                .balance(savedUser.getBalance())
                .status(savedUser.getStatus())
                .build();
    }

    /*
    Credit funds to wallet called on sell order
     */
    public UserResponse creditFunds(String userId, BigDecimal amount) {
        log.info("crediting funds to user{}",userId);
        Users users=userRepository.findById(userId).orElseThrow(()->new RuntimeException("User with ID " + userId + " not found"));
        users.setBalance(users.getBalance().add(amount));
        Users savedUser=userRepository.save(users);
        log.info("funds credited successfully to user with ID: {}", savedUser.getId());
        return UserResponse.builder()
                .id(savedUser.getId())
                .email(savedUser.getEmail())
                .firstName(savedUser.getFirstName())
                .lastName(savedUser.getLastName())
                .balance(savedUser.getBalance())
                .status(savedUser.getStatus())
                .build();
    }
}

