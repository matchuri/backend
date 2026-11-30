package matchuri.backend.domain.group;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import matchuri.backend.domain.group.entity.GroupRecommendation;
import matchuri.backend.domain.group.entity.GroupRecommendationCandidate;
import matchuri.backend.domain.group.entity.GroupRoom;
import matchuri.backend.domain.group.support.recommendation.GroupRecommendationHistoryReader;
import matchuri.backend.domain.member.entity.Member;
import matchuri.backend.domain.menu.entity.MenuItem;
import matchuri.backend.global.config.JpaConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest(showSql = false)
@Import({JpaConfig.class, GroupRecommendationHistoryReader.class})
@ActiveProfiles("test")
class GroupRecommendationHistoryRepositoryTest {

    @Autowired
    private EntityManager em;
    @Autowired
    private GroupRecommendationHistoryReader history;

    @Test
    void readsEveryDistinctWinnerInTheRoomsRolling24Hours() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 1, 12, 0);
        LocalDateTime cutoff = now.minusDays(1);
        Member owner = Member.createWithEncodedPassword("owner", "encoded", "방장", null);
        em.persist(owner);
        GroupRoom room = GroupRoom.createOwnedBy("첫 그룹", "FIRST", owner);
        GroupRoom other = GroupRoom.createOwnedBy("둘째 그룹", "SECOND", owner);
        em.persist(room);
        em.persist(other);

        MenuItem oldest = menu("oldest");
        MenuItem second = menu("second");
        MenuItem third = menu("third");
        MenuItem latest = menu("latest");
        finalizeMenu(room, oldest, cutoff.plusNanos(1_000));
        finalizeMenu(room, second, now.minusHours(10));
        finalizeMenu(room, third, now.minusHours(8));
        finalizeMenu(room, latest, now);
        finalizeMenu(room, latest, now.minusHours(1));
        finalizeMenu(room, menu("exactly-24h"), cutoff);
        finalizeMenu(room, menu("future"), now.plusSeconds(1));
        MenuItem otherWinner = menu("other-winner");
        finalizeMenu(other, otherWinner, now);
        em.flush();
        em.clear();

        assertThat(history.recentlyFinalizedMenuIds(room.getId(), now))
                .containsExactlyInAnyOrder(oldest.getId(), second.getId(), third.getId(), latest.getId());
        assertThat(history.recentlyFinalizedMenuIds(other.getId(), now)).containsExactly(otherWinner.getId());
    }

    private MenuItem menu(String code) {
        MenuItem menu = new MenuItem(code, code, code);
        em.persist(menu);
        return menu;
    }

    private void finalizeMenu(GroupRoom room, MenuItem menu, LocalDateTime endedAt) {
        GroupRecommendation session = new GroupRecommendation(room, endedAt.minusHours(1));
        em.persist(session);
        GroupRecommendationCandidate winner = new GroupRecommendationCandidate(session, menu, 1, 80, "{}");
        em.persist(winner);
        session.finalizeWith(winner, endedAt);
    }
}
