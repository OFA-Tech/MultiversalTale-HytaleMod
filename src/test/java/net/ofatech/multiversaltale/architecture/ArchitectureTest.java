package net.ofatech.multiversaltale.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.List;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModCommand;
import net.ofatech.multiversaltale.application.component.ModEventHandler;
import net.ofatech.multiversaltale.application.component.ModTask;
import net.ofatech.multiversaltale.domain.ports.platform.ModPlatform;

/** The layer rules from docs/architecture.md. They are the only guard, so keep them green. */
@AnalyzeClasses(packages = "net.ofatech.multiversaltale", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String ROOT = "net.ofatech.multiversaltale";
    /** ScienceCore's calculations: arithmetic only, with no server behind it. */
    private static final String SCIENCE = "net.ofatech.sciencecore.domain..";

    private static final String DOMAIN = ROOT + ".domain..";
    private static final String API = ROOT + ".api..";
    private static final String APPLICATION = ROOT + ".application..";
    private static final String INFRASTRUCTURE = ROOT + ".infrastructure..";
    private static final String PLATFORMS = ROOT + ".infrastructure.platforms..";
    private static final String MAIN = ROOT + ".Main";
    private static final String AUTO_SERVICE = "com.google.auto.service.AutoService";

    private static final List<Class<?>> COMPONENT_TYPES =
            List.of(ModCommand.class, ModEventHandler.class, FeatureModule.class, ModTask.class, ModPlatform.class);

    // These classes need a running server, so only their calls can be checked here.
    /** Another mod's classes load only if it is there, so one class names them and only its link touches it. */
    @ArchTest
    static final ArchRule onlyOneClassNamesHelixCore = noClasses()
            .that()
            .doNotHaveSimpleName("HelixCoreCalls")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("net.ofatech.helixcore..");

    @ArchTest
    static final ArchRule onlyOneClassNamesTechnicalCore = noClasses()
            .that(DescribedPredicate.describe(
                    "is outside TechnicalCoreCalls",
                    type -> !type.getName().matches(".*\\.TechnicalCoreCalls(\\$.*)?")))
            .should()
            .dependOnClassesThat()
            .resideInAPackage("net.ofatech.technicalcore..");

    /** Breaking and unloading an Air Maker is Hytale's: we make and move no item, so we cannot double or lose one. */
    @ArchTest
    static final ArchRule theAirMakerHandlesNoItems = noClasses()
            .that()
            .resideInAPackage(ROOT + "..room..")
            .should()
            .dependOnClassesThat()
            .haveNameMatching("com\\.hypixel\\..*(ItemContainer|ItemComponent|ItemUtils|InventoryComponent|Inventory)");

    @ArchTest
    static final ArchRule theSchedulerAsksItsLockWhetherItIsInATurn = methods()
            .that()
            .areDeclaredInClassesThat()
            .haveSimpleName("HytaleScheduler")
            .and()
            .haveName("inTurn")
            .should(reach("Turn", "held"));

    @ArchTest
    static final ArchRule stormsAskTheSkySinceWhenItShows = classes()
            .that()
            .haveSimpleName("StormModule")
            .should(new ArchCondition<JavaClass>("refer to SkyRunner.shownSince") {
                @Override
                public void check(JavaClass type, ConditionEvents events) {
                    boolean found = type.getMethodReferencesFromSelf().stream()
                            .anyMatch(to -> to.getTargetOwner().getSimpleName().equals("SkyRunner")
                                    && to.getName().equals("shownSince"));
                    events.add(new SimpleConditionEvent(type, found, type.getName() + " does not ask"));
                }
            });

    private static ArchCondition<JavaMethod> reach(String owner, String name) {
        return new ArchCondition<JavaMethod>("call " + owner + "." + name) {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                boolean found = method.getMethodCallsFromSelf().stream()
                        .anyMatch(to -> to.getTargetOwner().getSimpleName().equals(owner)
                                && to.getName().equals(name));
                events.add(new SimpleConditionEvent(method, found, method.getFullName() + " does not"));
            }
        };
    }

    @ArchTest
    static final ArchRule domainDependsOnNothing = classes()
            .that()
            .resideInAPackage(DOMAIN)
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", DOMAIN, SCIENCE);

    @ArchTest
    static final ArchRule apiDependsOnlyOnDomain = classes()
            .that()
            .resideInAPackage(API)
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", API, DOMAIN);

    @ArchTest
    static final ArchRule applicationDependsOnlyOnDomainAndApi = classes()
            .that()
            .resideInAPackage(APPLICATION)
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", API, DOMAIN, SCIENCE, APPLICATION, "com.google.auto.service..");

    @ArchTest
    static final ArchRule systemAndPersistenceDependOnlyOnDomain = classes()
            .that()
            .resideInAnyPackage(ROOT + ".infrastructure.system..", ROOT + ".infrastructure.persistence..")
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage(
                    "java..",
                    DOMAIN,
                    ROOT + ".infrastructure.system..",
                    ROOT + ".infrastructure.persistence..",
                    "com.google.gson..");

    @ArchTest
    static final ArchRule hytaleOnlyInPlatformsAndMain = noClasses()
            .that()
            .resideOutsideOfPackage(PLATFORMS)
            .and()
            .doNotHaveFullyQualifiedName(MAIN)
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.hypixel..");

    @ArchTest
    static final ArchRule nothingDependsOnPlatforms = noClasses()
            .that()
            .resideOutsideOfPackage(PLATFORMS)
            .and()
            .doNotHaveFullyQualifiedName(MAIN)
            .should()
            .dependOnClassesThat()
            .resideInAPackage(PLATFORMS);

    @ArchTest
    static final ArchRule platformsAreIndependent =
            slices().matching(ROOT + ".infrastructure.platforms.(*)..").should().notDependOnEachOther();

    @ArchTest
    static final ArchRule modPlatformDescriptorsAreSafeToLoad = classes()
            .that()
            .implement(ModPlatform.class)
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", ROOT + "..", "com.google.auto.service..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule mainOnlyDelegates = classes()
            .that()
            .haveFullyQualifiedName(MAIN)
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage(
                    "java..",
                    "javax.annotation..",
                    "com.hypixel.hytale.server.core.plugin..",
                    ROOT + ".application.runtime..",
                    ROOT + ".infrastructure.platforms.hytale");

    @ArchTest
    static final ArchRule componentsAreIndexedAndInjectable =
            classes().that(areConcreteComponents()).should(beAnnotatedWithAutoServiceAndHaveOnePublicConstructor());

    @ArchTest
    static final ArchRule classesAreFinal = classes()
            .that()
            .resideInAPackage(ROOT + "..")
            .and()
            .areNotInterfaces()
            .and()
            .areNotEnums()
            .and()
            .areNotAnonymousClasses()
            .should()
            .haveModifier(JavaModifier.FINAL);

    @ArchTest
    static final ArchRule noMutableStaticState = fields().that()
            .areDeclaredInClassesThat()
            .resideInAPackage(ROOT + "..")
            .and()
            .areStatic()
            .should()
            .beFinal();

    private static DescribedPredicate<JavaClass> areConcreteComponents() {
        return DescribedPredicate.describe(
                "are concrete components",
                javaClass -> !javaClass.isInterface()
                        && !javaClass.getModifiers().contains(JavaModifier.ABSTRACT)
                        && COMPONENT_TYPES.stream().anyMatch(javaClass::isAssignableTo));
    }

    private static ArchCondition<JavaClass> beAnnotatedWithAutoServiceAndHaveOnePublicConstructor() {
        return new ArchCondition<>("be annotated with @AutoService and have exactly one public constructor") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                if (!javaClass.isAnnotatedWith(AUTO_SERVICE)) {
                    events.add(SimpleConditionEvent.violated(
                            javaClass,
                            javaClass.getName() + " is not annotated with @AutoService, so it never registers"));
                }
                long publicConstructors = javaClass.getConstructors().stream()
                        .filter(c -> c.getModifiers().contains(JavaModifier.PUBLIC))
                        .count();
                if (publicConstructors != 1) {
                    events.add(SimpleConditionEvent.violated(
                            javaClass, javaClass.getName() + " has " + publicConstructors + " public constructors"));
                }
            }
        };
    }
}
