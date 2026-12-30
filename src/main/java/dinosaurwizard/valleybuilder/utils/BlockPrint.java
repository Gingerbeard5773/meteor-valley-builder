
/**

    BlockPrint

**/

package dinosaurwizard.valleybuilder.utils;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class BlockPrint {
    public final BlockPos blockPos;
    public final BlockState required;
    public final BlockHitResult hit;

    public BlockPrint(BlockPos blockPos, BlockState required, BlockHitResult hit) {
        this.blockPos = blockPos;
        this.required = required;
        this.hit = hit;
    }

    public static boolean isValid(BlockPos.MutableBlockPos blockPos, BlockState existing) {
        // Spot must be air or some other replaceable block
        if (!existing.canBeReplaced()) return false;

        // Must be within world boundaries
        if (!Level.isInSpawnableBounds(blockPos)) return false;

        return true;
    }

    public static boolean isValid(BlockPos.MutableBlockPos blockPos, BlockState existing, BlockState required) {
        // Spot cannot be required blockstate
        if (required.getBlock() == existing.getBlock()) return false;

        // Check if legally placeable. For example, if its a torch, it can only be placed onto another block.
        if (!required.canSurvive(mc.level, blockPos)) return false;

        // No intersecting entities at our position
        if (!mc.level.isUnobstructed(required, blockPos, CollisionContext.empty())) return false;

        return true;
    }

    // AIR SHAPE is the shape that air-place utilizes. It is slightly smaller than a normal minecraft block.
    private static final VoxelShape AIR_SHAPE = Shapes.box(0.01, 0.01, 0.01, 1.0 - 0.01, 1.0 - 0.01, 1.0 - 0.01);

    private static final double[] samples = {1.0 / 6.0, 0.5, 5.0 / 6.0};

    // Gets a list of relevant vertices on a block shape's specific face
    public static Set<Vec3> getShapeFacePoints(BlockPos blockPos, Direction face) {
        Set<Vec3> points = new LinkedHashSet<>();

        BlockState blockState = mc.level.getBlockState(blockPos);
        VoxelShape shape = blockState.canBeReplaced() ? AIR_SHAPE : blockState.getShape(mc.level, blockPos);

        for (AABB box : shape.toAabbs()) {
            double minX = box.minX + blockPos.getX();
            double minY = box.minY + blockPos.getY();
            double minZ = box.minZ + blockPos.getZ();
            double maxX = box.maxX + blockPos.getX();
            double maxY = box.maxY + blockPos.getY();
            double maxZ = box.maxZ + blockPos.getZ();

            for (double u : samples) {
                for (double v : samples) {
                    double x  = Mth.lerp(u, minX, maxX);
                    double y  = Mth.lerp(u, minY, maxY);
                    double z  = Mth.lerp(u, minZ, maxZ);
                    double x2 = Mth.lerp(v, minX, maxX);
                    double y2 = Mth.lerp(v, minY, maxY);
                    double z2 = Mth.lerp(v, minZ, maxZ);

                    switch (face) {
                        case DOWN ->  points.add(new Vec3(x, minY, z2));
                        case UP ->    points.add(new Vec3(x, maxY, z2));
                        case NORTH -> points.add(new Vec3(x, y2, minZ));
                        case SOUTH -> points.add(new Vec3(x, y2, maxZ));
                        case WEST ->  points.add(new Vec3(minX, y, z2));
                        case EAST ->  points.add(new Vec3(maxX, y, z2));
                    }
                }
            }
        }

        return points;
    }
    
    // Finds what block valley builder should place at a world block position
    public static Block getRequiredBlock(BlockPos blockPos, List<Block> blocks, Pattern pattern) {
        switch (pattern) {
            // Randomized
            case Random: {
                long hash = 0x9E3779B97F4A7C15L;
                hash ^= blockPos.getX() * 0xBF58476D1CE4E5B9L;
                hash ^= blockPos.getY() * 0x94D049BB133111EBL;
                hash ^= blockPos.getZ() * 0xD6E8FEB86659FD93L;
                hash ^= hash >>> 30;
                hash *= 0xBF58476D1CE4E5B9L;
                hash ^= hash >>> 27;
                hash *= 0x94D049BB133111EBL;
                hash ^= hash >>> 31;
                int index = Math.floorMod(hash, blocks.size());
                return blocks.get(index);
            }
            // Diagonal stripes only X/Z 
            case DiagonalFloor: {
                int index = Math.floorMod(blockPos.getX() + blockPos.getZ(), blocks.size());
                return blocks.get(index);
            }
            // Diagonal stripes all axises
            case DiagonalWall: {
                int index = Math.floorMod(blockPos.getX() + blockPos.getY() + blockPos.getZ(), blocks.size());
                return blocks.get(index);
            }
            // Straight stripes along the X axis
            case StripesX: {
                int index = Math.floorMod(blockPos.getX(), blocks.size());
                return blocks.get(index);
            }
            // Straight stripes along the Z axis
            case StripesZ: {
                int index = Math.floorMod(blockPos.getZ(), blocks.size());
                return blocks.get(index);
            }
            // Straight stripes along the Y axis
            case StripesY: {
                int index = Math.floorMod(blockPos.getY(), blocks.size());
                return blocks.get(index);
            }
        }

        return blocks.getFirst();
    }

    public enum Pattern {
        None,
        Random,
        DiagonalFloor,
        DiagonalWall,
        StripesX,
        StripesZ,
        StripesY;

        public boolean none() {
            return this == None;
        }
    }
}
