package matchuri.backend.domain.group.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import matchuri.backend.domain.group.entity.GroupRecommendation;

public interface GroupRecommendationRepositoryCustom {

    List<Long> findFinalizedMenuIds(Long roomId, LocalDateTime after, LocalDateTime through);

    List<GroupRecommendationStatusQueryRow> findLatestStatusesByRoomIds(Collection<Long> roomIds);

    List<GroupRecommendation> findHistoryForActiveMember(Long memberId);
}
