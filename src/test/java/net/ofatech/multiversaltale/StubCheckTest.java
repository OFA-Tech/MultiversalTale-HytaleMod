package net.ofatech.multiversaltale;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class StubCheckTest {

    public interface Stub {
        List<String> names(int most);
    }

    public interface Same {
        List<String> names(int most);

        void more();
    }

    public interface OtherElement {
        List<Integer> names(int most);
    }

    public abstract static class AClass {
        public abstract List<String> names(int most);
    }

    @Test
    void aRealTypeWithEverythingTheStubHasFits() {
        assertThat(StubCheck.misfits(Stub.class, Same.class)).isEmpty();
    }

    @Test
    void aChangedSignatureOrKindIsNamed() {
        assertThat(StubCheck.misfits(Stub.class, OtherElement.class))
                .singleElement()
                .asString()
                .contains("names");
        assertThat(StubCheck.misfits(Stub.class, AClass.class))
                .singleElement()
                .asString()
                .contains("a class");
    }
}
