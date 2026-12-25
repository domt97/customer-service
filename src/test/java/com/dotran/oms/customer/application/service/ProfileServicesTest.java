package com.dotran.oms.customer.application.service;

import com.dotran.oms.core.domain.id.CustomerId;
import com.dotran.oms.customer.application.command.DeleteProfileCmd;
import com.dotran.oms.customer.application.command.SaveProfileCmd;
import com.dotran.oms.customer.application.dto.SavedProfile;
import com.dotran.oms.customer.application.exception.ProfileChangedException;
import com.dotran.oms.customer.application.exception.ProfileNotFoundException;
import com.dotran.oms.customer.application.exception.SignedInUserChangedException;
import com.dotran.oms.customer.application.repository.CustomerProfileRepository;
import com.dotran.oms.customer.domain.model.CustomerName;
import com.dotran.oms.customer.domain.model.CustomerProfile;
import com.dotran.oms.customer.domain.model.PhoneNumber;
import com.dotran.oms.customer.domain.model.ProfileRevision;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Get, save and delete a profile")
class ProfileServicesTest {

    private static final CustomerId LAN = CustomerId.newCustomerId();
    private static final CustomerId MINH = CustomerId.newCustomerId();
    private static final CustomerName NAME = new CustomerName("Lan");
    private static final CustomerName OTHER_NAME = new CustomerName("Lan Nguyen");
    private static final PhoneNumber PHONE = new PhoneNumber("+84901234567");
    private static final ProfileRevision OLD = new ProfileRevision("not-one-of-ours");

    /** One row; {@code before} runs what another transaction commits just before the next write. */
    private static final class OneRow implements CustomerProfileRepository {
        private CustomerProfile row;
        private int writes;
        private final Deque<Runnable> before = new ArrayDeque<>();

        private void otherTransaction() {
            if (!before.isEmpty()) {
                before.poll().run();
            }
        }

        @Override
        public Optional<CustomerProfile> find(CustomerId customerId) {
            return Optional.ofNullable(row).filter(p -> p.customerId().equals(customerId));
        }

        @Override
        public boolean insertIfAbsent(CustomerProfile profile) {
            CustomerProfile seen = row;
            otherTransaction();
            if (row != null || seen != row) {
                return false;
            }
            row = profile;
            writes++;
            return true;
        }

        @Override
        public boolean update(CustomerProfile changed, ProfileRevision from) {
            otherTransaction();
            if (row == null || !row.revision().equals(from)) {
                return false;
            }
            row = changed;
            writes++;
            return true;
        }

        @Override
        public void delete(CustomerId customerId) {
            if (row != null && row.customerId().equals(customerId)) {
                row = null;
                writes++;
            }
        }
    }

    private final OneRow db = new OneRow();
    private final SaveProfileService save = new SaveProfileService(db);

    private static SaveProfileCmd cmd(CustomerName name, ProfileRevision revision) {
        return new SaveProfileCmd(LAN, LAN, name, PHONE, revision);
    }

    private CustomerProfile stored(CustomerName name) {
        db.row = CustomerProfile.create(LAN, name, PHONE);
        return db.row;
    }

    @Test
    @DisplayName("another user than the page was loaded for: refused before anything is read or written")
    void otherUser() {
        CustomerProfile lan = stored(NAME);
        assertThatThrownBy(() -> save.save(new SaveProfileCmd(LAN, MINH, OTHER_NAME, PHONE, lan.revision())))
                .isInstanceOf(SignedInUserChangedException.class);
        assertThatThrownBy(() -> new DeleteProfileService(db).delete(new DeleteProfileCmd(LAN, MINH)))
                .isInstanceOf(SignedInUserChangedException.class);
        assertThat(db.row).isSameAs(lan);
    }

    @Test
    @DisplayName("no profile: created without a revision, 404 with one")
    void create() {
        assertThatThrownBy(() -> save.save(cmd(NAME, OLD))).isInstanceOf(ProfileNotFoundException.class);
        SavedProfile saved = save.save(cmd(NAME, null));
        assertThat(saved.created()).isTrue();
        assertThat(db.row).isEqualTo(saved.profile());
    }

    @Test
    @DisplayName("the same content is never written again, whatever the revision")
    void sameContent() {
        CustomerProfile lan = stored(NAME);
        for (ProfileRevision revision : new ProfileRevision[]{null, OLD, lan.revision()}) {
            SavedProfile saved = save.save(cmd(NAME, revision));
            assertThat(saved.created()).isFalse();
            assertThat(saved.profile()).isEqualTo(lan);
        }
        assertThat(db.writes).isZero();
    }

    @Test
    @DisplayName("other content: only from the stored revision; missing or old → PROFILE_CHANGED")
    void change() {
        CustomerProfile lan = stored(NAME);
        assertThatThrownBy(() -> save.save(cmd(OTHER_NAME, null))).isInstanceOf(ProfileChangedException.class);
        assertThatThrownBy(() -> save.save(cmd(OTHER_NAME, OLD))).isInstanceOf(ProfileChangedException.class);
        assertThat(db.writes).isZero();

        SavedProfile saved = save.save(cmd(OTHER_NAME, lan.revision()));
        assertThat(saved.created()).isFalse();
        assertThat(saved.profile().name()).isEqualTo(OTHER_NAME);
        assertThat(saved.profile().revision()).isNotEqualTo(lan.revision());
        assertThat(db.row).isEqualTo(saved.profile());
    }

    @Test
    @DisplayName("another create came first: the same content is fine, other content is PROFILE_CHANGED")
    void createdMeanwhile() {
        db.before.add(() -> stored(NAME));
        assertThat(save.save(cmd(NAME, null)).created()).isFalse();
        db.row = null;
        db.before.add(() -> stored(OTHER_NAME));
        assertThatThrownBy(() -> save.save(cmd(NAME, null))).isInstanceOf(ProfileChangedException.class);
        assertThat(db.writes).isZero();
    }

    @Test
    @DisplayName("another edit came first: the same content is fine, other content is PROFILE_CHANGED, a delete is 404")
    void changedMeanwhile() {
        ProfileRevision seen = stored(NAME).revision();
        db.before.add(() -> stored(OTHER_NAME));
        assertThat(save.save(cmd(OTHER_NAME, seen)).profile()).isEqualTo(db.row);

        ProfileRevision second = stored(NAME).revision();
        db.before.add(() -> stored(new CustomerName("Someone")));
        assertThatThrownBy(() -> save.save(cmd(OTHER_NAME, second))).isInstanceOf(ProfileChangedException.class);

        ProfileRevision third = stored(NAME).revision();
        db.before.add(() -> db.row = null);
        assertThatThrownBy(() -> save.save(cmd(OTHER_NAME, third))).isInstanceOf(ProfileNotFoundException.class);
        assertThat(db.writes).isZero();
    }

    @Test
    @DisplayName("a create that meets a profile being deleted tries once more, then gives up with PROFILE_CHANGED")
    void createMeetsDelete() {
        CustomerProfileRepository deleting = new CustomerProfileRepository() {
            private int inserts;

            @Override
            public Optional<CustomerProfile> find(CustomerId customerId) {
                return Optional.empty();
            }

            @Override
            public boolean insertIfAbsent(CustomerProfile profile) {
                assertThat(++inserts).as("at most two passes").isLessThanOrEqualTo(2);
                return false;
            }

            @Override
            public boolean update(CustomerProfile changed, ProfileRevision from) {
                throw new AssertionError();
            }

            @Override
            public void delete(CustomerId customerId) {
                throw new AssertionError();
            }
        };
        assertThatThrownBy(() -> new SaveProfileService(deleting).save(cmd(NAME, null)))
                .isInstanceOf(ProfileChangedException.class);
    }

    @Test
    @DisplayName("get: the profile, or 404; delete: gone, and a repeat does nothing")
    void getAndDelete() {
        GetProfileService get = new GetProfileService(db);
        CustomerProfile lan = stored(NAME);
        assertThat(get.get(LAN)).isEqualTo(lan);
        assertThatThrownBy(() -> get.get(MINH)).isInstanceOf(ProfileNotFoundException.class);

        DeleteProfileService delete = new DeleteProfileService(db);
        delete.delete(new DeleteProfileCmd(LAN, LAN));
        delete.delete(new DeleteProfileCmd(LAN, LAN));
        assertThatThrownBy(() -> get.get(LAN)).isInstanceOf(ProfileNotFoundException.class);
    }
}
