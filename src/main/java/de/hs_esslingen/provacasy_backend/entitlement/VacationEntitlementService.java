package de.hs_esslingen.provacasy_backend.entitlement;

import java.time.Year;
import java.time.ZoneId;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.hs_esslingen.provacasy_backend.dto.VacationEntitlementRequest;
import de.hs_esslingen.provacasy_backend.exception.InvalidRequestException;
import de.hs_esslingen.provacasy_backend.exception.ResourceNotFoundException;
import de.hs_esslingen.provacasy_backend.user.User;
import de.hs_esslingen.provacasy_backend.user.UserRepository;

@Service
public class VacationEntitlementService {

    private static final short DEFAULT_DAYS = 30;
    private final VacationEntitlementRepository repository;
    private final UserRepository userRepository;
    private final VacationEntitlementMapper mapper;

    public VacationEntitlementService(VacationEntitlementRepository repository,
            UserRepository userRepository, VacationEntitlementMapper mapper) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public int getEntitlement(UUID userId, int year) {
        return repository.findById(new VacationEntitlementId(userId, (short) year))
                .or(() -> repository.findLatestBefore(userId, (short) year))
                .map(VacationEntitlement::getDays)
                .orElse(DEFAULT_DAYS);
    }

    @Transactional
    public de.hs_esslingen.provacasy_backend.dto.VacationEntitlement setEntitlement(
            UUID userId, Integer year, VacationEntitlementRequest request) {
        if (year == null || year != Year.now(ZoneId.of("Europe/Berlin")).getValue()) {
            throw new InvalidRequestException("Only the current year's entitlement may be changed.");
        }
        Integer days = request == null ? null : request.getDays();
        if (days == null || days < 0 || days > Short.MAX_VALUE) {
            throw new InvalidRequestException("Entitlement days must be between 0 and 32767.");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        if (!user.isFacultyMember()) {
            throw new InvalidRequestException("User is not a known faculty member.");
        }
        VacationEntitlementId id = new VacationEntitlementId(userId, year.shortValue());
        VacationEntitlement entitlement = repository.findById(id)
                .orElseGet(() -> new VacationEntitlement(user, year.shortValue(), days.shortValue()));
        entitlement.setDays(days.shortValue());
        return mapper.toDto(repository.save(entitlement));
    }
}
