package com.rakire.auth;

import com.rakire.domain.auth.OtpChallenge;
import com.rakire.domain.common.City;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.monetization.Wallet;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.CityRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.WalletRepository;
import com.rakire.security.AuthProperties;
import com.rakire.security.TokenService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class AuthService {

    public record AuthResult(TokenService.IssuedTokens tokens, User user, boolean newUser) {}

    private static final Pattern USERNAME = Pattern.compile("^[a-z0-9._]{3,30}$");
    private static final Pattern COUNTRY = Pattern.compile("^[A-Z]{2}$");

    private final OtpService otpService;
    private final TokenService tokenService;
    private final UserRepository users;
    private final CityRepository cities;
    private final WalletRepository wallets;
    private final AuthProperties props;

    public AuthService(OtpService otpService, TokenService tokenService, UserRepository users,
                       CityRepository cities, WalletRepository wallets, AuthProperties props) {
        this.otpService = otpService;
        this.tokenService = tokenService;
        this.users = users;
        this.cities = cities;
        this.wallets = wallets;
        this.props = props;
    }

    /**
     * noRollbackFor : les tentatives échouées doivent être enregistrées même quand on lève une erreur.
     * Aucune écriture métier n'a lieu avant les validations, donc rien d'incohérent n'est validé.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult verifyOtp(String rawPhone, String code, RegistrationInput registration,
                                String userAgent, String clientIp) {
        String phone = PhoneNumbers.normalize(rawPhone);
        OtpChallenge challenge = otpService.checkCode(phone, code, clientIp);

        Optional<User> existing = users.findByPhone(phone);
        boolean isNew = existing.isEmpty();
        User user;
        if (isNew) {
            if (registration == null) {
                // Le code reste valide : l'app peut renvoyer la même requête avec "registration".
                throw new ApiException(ErrorCode.REGISTRATION_REQUIRED, "Complétez votre profil pour créer le compte");
            }
            user = register(phone, registration);
        } else {
            user = existing.get();
            if (user.getStatus() != UserStatus.ACTIVE) {
                throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Ce compte n'est pas actif");
            }
        }

        challenge.consume(Instant.now());
        TokenService.IssuedTokens tokens = tokenService.issue(user, UUID.randomUUID(), userAgent);
        return new AuthResult(tokens, user, isNew);
    }

    private User register(String phone, RegistrationInput r) {
        String username = r.username() == null ? "" : r.username().trim().toLowerCase(Locale.ROOT);
        if (!USERNAME.matcher(username).matches()) {
            throw invalid("Nom d'utilisateur : 3 à 30 caractères (lettres minuscules, chiffres, point, tiret bas)");
        }
        if (users.existsByUsername(username)) {
            throw new ApiException(ErrorCode.USERNAME_TAKEN, "Ce nom d'utilisateur est déjà pris");
        }

        String displayName = r.displayName() == null ? "" : r.displayName().trim();
        if (displayName.isEmpty() || displayName.length() > 60) {
            throw invalid("Le nom affiché doit faire entre 1 et 60 caractères");
        }

        LocalDate birthDate = r.birthDate();
        LocalDate today = LocalDate.now();
        if (birthDate == null || birthDate.isAfter(today) || birthDate.isBefore(today.minusYears(120))) {
            throw invalid("Date de naissance invalide");
        }
        if (Period.between(birthDate, today).getYears() < props.minAge()) {
            throw new ApiException(ErrorCode.UNDERAGE,
                    "Vous devez avoir au moins " + props.minAge() + " ans pour créer un compte");
        }

        String country = r.countryCode() == null ? "" : r.countryCode().trim().toUpperCase(Locale.ROOT);
        if (!COUNTRY.matcher(country).matches()) {
            throw invalid("Code pays invalide (ex. BF)");
        }

        User user = new User();
        user.setPhone(phone);
        user.setUsername(username);
        user.setDisplayName(displayName);
        user.setBirthDate(birthDate);
        user.setCountryCode(country);
        if (r.language() != null && !r.language().isBlank()) {
            user.setLanguage(r.language().trim().toLowerCase(Locale.ROOT));
        }
        if (r.cityId() != null) {
            City city = cities.findById(r.cityId())
                    .filter(c -> c.getCountryCode().equals(country))
                    .orElseThrow(() -> invalid("Ville inconnue pour ce pays"));
            user.setCity(city);
        }

        users.save(user);
        wallets.save(new Wallet(user));
        return user;
    }

    private static ApiException invalid(String message) {
        return new ApiException(ErrorCode.INVALID_REGISTRATION, message);
    }
}
