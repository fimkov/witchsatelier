package com.fimkov.witchsatelier.client.fx;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoleCloudTest {
    private static final Vec3 VIEW_LEFT = new Vec3(1, 0, 0);
    private static final Vec3 VIEW_UP = new Vec3(0, 1, 0);

    @Test
    void theVisibleShapeRotatesWithTheSoles() {
        var standing = new SoleCloud(Vec3.ZERO, new Vec3(0, -1, 0), VIEW_LEFT, 1).silhouette(VIEW_LEFT, VIEW_UP);
        var tilted = new SoleCloud(Vec3.ZERO, VIEW_LEFT, VIEW_UP, 1).silhouette(VIEW_LEFT, VIEW_UP);

        assertEquals(1, standing.left().dot(VIEW_LEFT), 1e-6);
        assertEquals(1, tilted.left().dot(VIEW_UP), 1e-6);
        assertEquals(standing.up().length(), tilted.up().length(), 1e-6);
        assertTrue(standing.up().length() > 0.5 && standing.up().length() < 0.7);
    }

    @Test
    void theCloudWidenedByItsFootprintIsStillVisibleEdgeOn() {
        var faceOn = new SoleCloud(Vec3.ZERO, new Vec3(0, 0, 1), VIEW_LEFT, 1).silhouette(VIEW_LEFT, VIEW_UP);
        var edgeOn = new SoleCloud(Vec3.ZERO, VIEW_UP, VIEW_LEFT, 1).silhouette(VIEW_LEFT, VIEW_UP);

        assertTrue(edgeOn.up().lengthSqr() > 0);
        assertTrue(faceOn.up().lengthSqr() > edgeOn.up().lengthSqr());
    }
}
