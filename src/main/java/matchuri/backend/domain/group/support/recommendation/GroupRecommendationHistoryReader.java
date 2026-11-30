package matchuri.backend.domain.group.support.recommendation;

import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import matchuri.backend.domain.group.entity.GroupMenuActionType;
import matchuri.backend.domain.group.repository.GroupMenuActionRepository;
import matchuri.backend.domain.group.repository.GroupRecommendationRepository;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class GroupRecommendationHistoryReader {

    private static final long RECENT_MENU_EXCLUSION_HOURS = 24;

    private final GroupMenuActionRepository groupMenuActionRepository;
    private final GroupRecommendationRepository groupRecommendationRepository;

    public List<Long> recentlyFinalizedMenuIds(Long groupRoomId, LocalDateTime generatedAt) {
        return groupRecommendationRepository.findFinalizedMenuIds(
                groupRoomId, generatedAt.minusHours(RECENT_MENU_EXCLUSION_HOURS), generatedAt);
    }

    public List<Long> recentlySkippedMenuIds(Long groupRoomId, LocalDateTime generatedAt) {
        LocalDateTime threshold = generatedAt.minusHours(RECENT_MENU_EXCLUSION_HOURS);

        return groupMenuActionRepository.findMenuItemIdsByGroupRoomIdAndActionTypeAndCreatedAtAfter(
                groupRoomId,
                GroupMenuActionType.SKIP,
                threshold
        );
    }
}

