package dev.deadlockmc.movement.physics;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;
class MovementRulesTest {
    @Test void traversalContract(){assertTrue(MovementChecks.runAll()>=40);}
}
