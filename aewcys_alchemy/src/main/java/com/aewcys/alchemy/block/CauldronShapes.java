package com.aewcys.alchemy.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/**
 * Per-cauldron 3x3x3 VoxelShape tables matched to each furnace's 3D blockbench silhouette
 * while preserving the hollow front viewing chamber (when unsealed) and glass seal pane (when sealed).
 */
final class CauldronShapes {
    private static final Map<CauldronType, Map<Direction, VoxelShape[]>> OPEN_SHAPES = buildAll(false);
    private static final Map<CauldronType, Map<Direction, VoxelShape[]>> SEALED_SHAPES = buildAll(true);

    private CauldronShapes() {
    }

    static VoxelShape getShape(CauldronType type, Direction facing, boolean sealed, int part) {
        Map<CauldronType, Map<Direction, VoxelShape[]>> byType = sealed ? SEALED_SHAPES : OPEN_SHAPES;
        return byType.get(type).get(facing)[part];
    }

    private static Map<CauldronType, Map<Direction, VoxelShape[]>> buildAll(boolean sealed) {
        Map<CauldronType, Map<Direction, VoxelShape[]>> result = new EnumMap<>(CauldronType.class);
        for (CauldronType type : CauldronType.values()) {
            result.put(type, buildShapeMap(type, sealed));
        }
        return result;
    }

    private static Map<Direction, VoxelShape[]> buildShapeMap(CauldronType type, boolean sealed) {
        VoxelShape[] northParts = new VoxelShape[AlchemyFurnaceBlock.PART_COUNT];
        for (int part = 0; part < AlchemyFurnaceBlock.PART_COUNT; part++) {
            int[] offset = AlchemyFurnaceBlock.fromPart(part);
            int u = offset[0]; // +1 west (-X), 0 center, -1 east (+X)
            int y = offset[1]; // -1 bottom, 0 middle, +1 top
            int d = offset[2]; // -1 front (-Z), 0 middle, +1 back (+Z)

            northParts[part] = switch (type) {
                case BAGUA -> buildBaguaCell(u, y, d, sealed);
                case LIHUO_CRIMSON -> buildLihuoCell(u, y, d, sealed);
                case XUANBING_JADE -> buildXuanbingCell(u, y, d, sealed);
                case JIUXIAO_THUNDER -> buildJiuxiaoCell(u, y, d, sealed);
            };
        }

        Map<Direction, VoxelShape[]> map = new EnumMap<>(Direction.class);
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            VoxelShape[] rotated = new VoxelShape[AlchemyFurnaceBlock.PART_COUNT];
            for (int p = 0; p < AlchemyFurnaceBlock.PART_COUNT; p++) {
                rotated[p] = rotateShape(Direction.NORTH, dir, northParts[p]);
            }
            map.put(dir, rotated);
        }
        return map;
    }

    private static VoxelShape buildBaguaCell(int u, int y, int d, boolean sealed) {
        if (y == -1) {
            if (u == 0 && d == 0) {
                return Block.box(0, 10.4, 0, 16, 16, 16);
            }
            if ((u == 0) ^ (d == 0)) {
                return Shapes.or(
                        inwardBox(u, d, 12.1, 13.5, 4.3, 5.5, 16.0),
                        cardinalLegFoot(u, d)
                );
            }
            return Shapes.or(
                    cornerBox(u, d, 13.5, 16.0, 3.8, 2.2),
                    cornerBox(u, d, 13.5, 16.0, 2.2, 3.8)
            );
        }
        if (y == 0) {
            if (u == 0 && d == 0) {
                return Block.box(0, 10.6, 0, 16, 16, 16);
            }
            if (u == 0 && d == -1) {
                VoxelShape cell = Shapes.or(
                        Block.box(0, 0, 10.5, 2.2, 11.6, 16),
                        Block.box(13.8, 0, 10.5, 16, 11.6, 16),
                        Block.box(0, 9.8, 10.5, 16, 11.6, 16),
                        Block.box(0, 11.6, 10.2, 16, 12.9, 16),
                        Block.box(0, 12.9, 11.0, 16, 16, 16)
                );
                return sealed ? Shapes.or(cell, sealedWindowPane()) : cell;
            }
            if (u == 0 && d == 1) {
                return Shapes.or(
                        Block.box(0, 0, 0, 16, 11.6, 5.5),
                        Block.box(0, 11.6, 0, 16, 12.9, 5.8),
                        Block.box(0, 12.9, 0, 16, 16, 5.1)
                );
            }
            if (d == 0) {
                return Shapes.or(
                        sideBox(u, 0, 11.6, 0, 6.2, 0, 16),
                        sideBox(u, 11.6, 12.9, 0, 5.8, 0, 16),
                        sideBox(u, 12.9, 16.0, 0, 5.1, 0, 16),
                        sideBox(u, 7.4, 10.4, 5.0, 12.8, 6.0, 10.0),
                        sideBox(u, 10.2, 16.0, 10.0, 12.6, 6.0, 10.0)
                );
            }
            return Shapes.or(
                    cornerBox(u, d, 0.0, 12.9, 4.2, 2.75),
                    cornerBox(u, d, 0.0, 12.9, 2.75, 4.2),
                    cornerBox(u, d, 12.9, 16.0, 1.5, 1.5)
            );
        }
        // y == +1
        if (u == 0 && d == 0) {
            return Shapes.or(
                    Block.box(0, 0, 0, 16, 5.4, 16),
                    Block.box(1.2, 5.4, 1.2, 14.8, 7.1, 14.8),
                    Block.box(3.3, 7.1, 3.3, 12.7, 8.7, 12.7),
                    Block.box(5.4, 8.7, 5.4, 10.6, 15.8, 10.6)
            );
        }
        if (u == 0) {
            int z1 = d == -1 ? 11 : 0;
            int z2 = d == -1 ? 16 : 5;
            int lidZ1 = d == -1 ? 13 : 0;
            int lidZ2 = d == -1 ? 16 : 3;
            return Shapes.or(
                    Block.box(0, 0, z1, 16, 1.9, z2),
                    Block.box(0, 1.9, lidZ1, 16, 3.6, lidZ2)
            );
        }
        if (d == 0) {
            return Shapes.or(
                    sideBox(u, 0.0, 1.9, 0.0, 5.1, 0, 16),
                    sideBox(u, 1.9, 3.6, 0.0, 2.9, 0, 16),
                    sideBox(u, 0.0, 3.6, 10.0, 12.6, 6.0, 10.0),
                    sideBox(u, 3.6, 6.5, 9.9, 14.8, 5.9, 10.1)
            );
        }
        return cornerBox(u, d, 0.0, 1.3, 1.5, 1.5);
    }

    private static VoxelShape buildLihuoCell(int u, int y, int d, boolean sealed) {
        if (y == -1) {
            if (u == 0 && d == 0) {
                return Block.box(0, 6.8, 0, 16, 14.4, 16);
            }
            if (u == 0 && d == -1) {
                return Shapes.or(
                        Block.box(0, 6.8, 11.4, 16, 9.2, 16),
                        Block.box(0, 9.2, 9.8, 16, 11.4, 16),
                        Block.box(0, 11.4, 9.2, 16, 13.5, 16),
                        Block.box(0, 13.5, 10.2, 16, 15.3, 16),
                        Block.box(0, 15.3, 10.2, 3.5, 16.0, 13.1),
                        Block.box(12.5, 15.3, 10.2, 16, 16.0, 13.1)
                );
            }
            if (u == 0 && d == 1) {
                return Shapes.or(
                        Block.box(7.3, 0.6, 6.1, 8.7, 13.5, 7.3),
                        Block.box(0, 6.8, 0, 16, 9.2, 4.6),
                        Block.box(0, 9.2, 0, 16, 11.4, 6.2),
                        Block.box(0, 11.4, 0, 16, 13.5, 6.8),
                        Block.box(0, 13.5, 0, 16, 16.0, 5.8)
                );
            }
            if (d == 0) {
                return Shapes.or(
                        sideBox(u, 6.8, 9.2, 0.0, 4.6, 0, 16),
                        sideBox(u, 9.2, 11.4, 0.0, 6.2, 0, 16),
                        sideBox(u, 11.4, 13.5, 0.0, 6.8, 0, 16),
                        sideBox(u, 13.5, 16.0, 0.0, 5.8, 0, 16),
                        sideBox(u, 14.4, 16.0, 5.7, 6.6, 1.4, 14.6)
                );
            }
            // 4 corner legs + diagonal chains + belly tiers
            return Shapes.or(
                    cornerRegion(u, d, 2.4, 0.0, 2.4, 9.6, 3.8, 9.6),
                    cornerRegion(u, d, 3.0, 3.8, 3.0, 8.2, 5.6, 8.2),
                    cornerRegion(u, d, 2.6, 5.6, 2.6, 8.0, 11.6, 8.0),
                    cornerRegion(u, d, 8.2, 0.7, 5.2, 9.9, 7.9, 9.5),
                    cornerRegion(u, d, 5.3, 7.4, 6.1, 9.5, 14.3, 7.8),
                    cornerBox(u, d, 6.8, 9.2, 4.6, 4.6),
                    cornerBox(u, d, 9.2, 11.4, 6.2, 6.2),
                    cornerBox(u, d, 11.4, 13.5, 6.8, 6.8),
                    cornerBox(u, d, 13.5, 16.0, 6.4, 6.4)
            );
        }
        if (y == 0) {
            if (u == 0 && d == 0) {
                return Block.box(0, 10.6, 0, 16, 16.0, 16);
            }
            if (u == 0 && d == -1) {
                VoxelShape cell = Shapes.or(
                        Block.box(0, 0, 10.2, 2.2, 9.8, 13.1),
                        Block.box(13.8, 0, 10.2, 16, 9.8, 13.1),
                        Block.box(2.2, 8.8, 10.5, 3.5, 9.8, 12.8),
                        Block.box(12.5, 8.8, 10.5, 13.8, 9.8, 12.8),
                        Block.box(0, 9.8, 10.2, 16, 11.6, 13.1),
                        Block.box(0, 10.6, 12.8, 16, 11.6, 16),
                        Block.box(0, 11.6, 8.8, 16, 13.6, 16),
                        Block.box(0, 13.6, 10.4, 16, 16.0, 16)
                );
                return sealed ? Shapes.or(cell, sealedWindowPane()) : cell;
            }
            if (u == 0 && d == 1) {
                return Shapes.or(
                        Block.box(0, 0, 0, 16, 11.6, 5.8),
                        Block.box(5.2, 2.2, 5.7, 10.8, 7.6, 6.8),
                        Block.box(6.6, 8.6, 5.7, 9.4, 11.0, 7.8),
                        Block.box(7.3, 0.0, 6.1, 8.7, 2.3, 7.1),
                        Block.box(0, 11.6, 0, 16, 13.6, 7.2),
                        Block.box(0, 13.6, 0, 16, 16.0, 5.6)
                );
            }
            if (d == 0) {
                return Shapes.or(
                        sideBox(u, 0, 11.6, 0.0, 5.8, 0, 16),
                        sideBox(u, 0, 10.6, 5.7, 6.6, 1.4, 14.6),
                        sideBox(u, 11.6, 13.6, 0.0, 7.2, 0, 16),
                        sideBox(u, 13.6, 16.0, 0.0, 5.6, 0, 16)
                );
            }
            return Shapes.or(
                    cornerBox(u, d, 0.0, 11.8, 6.4, 6.4),
                    cornerRegion(u, d, 3.4, 0.2, 3.4, 6.9, 5.4, 6.9),
                    cornerRegion(u, d, 4.2, 7.6, 4.2, 7.6, 10.0, 7.6),
                    cornerBox(u, d, 11.6, 13.6, 7.2, 7.2),
                    cornerBox(u, d, 13.6, 16.0, 5.6, 5.6),
                    cornerRegion(u, d, 1.4, 12.8, 1.4, 7.8, 16.0, 7.8),
                    cornerRegion(u, d, 3.4, 15.4, 3.4, 11.0, 16.0, 11.0)
            );
        }
        // y == +1: volcanic mouth (max y = 7.6 -> Y = 23.6) + 4 corner braziers
        if (u == 0 && d == 0) {
            return Shapes.or(
                    Block.box(0, 0.0, 0, 16, 0.4, 16),
                    Block.box(0, 0.4, 0, 16, 2.2, 16),
                    Block.box(0.8, 2.2, 0.8, 15.2, 3.6, 15.2),
                    Block.box(2.6, 2.2, 0.0, 13.4, 7.4, 0.8),
                    Block.box(2.6, 2.2, 15.2, 13.4, 7.4, 16.0),
                    Block.box(0.0, 2.2, 2.6, 0.8, 7.4, 13.4),
                    Block.box(15.2, 2.2, 2.6, 16.0, 7.4, 13.4)
            );
        }
        if (u == 0) {
            double c1 = d == -1 ? 10.4 : 0.0;
            double c2 = d == -1 ? 16.0 : 5.6;
            double s1 = d == -1 ? 11.6 : 0.0;
            double s2 = d == -1 ? 16.0 : 4.4;
            double r1 = d == -1 ? 13.6 : 0.0;
            double r2 = d == -1 ? 16.0 : 2.4;
            double l1 = d == -1 ? 13.2 : 2.2;
            double l2 = d == -1 ? 13.8 : 2.8;
            return Shapes.or(
                    Block.box(0, 0.0, c1, 16, 0.4, c2),
                    Block.box(0, 0.4, s1, 16, 2.2, s2),
                    Block.box(2.6, 2.2, r1, 13.4, 7.4, r2),
                    Block.box(2.2, 6.3, l1, 13.8, 7.6, l2)
            );
        }
        if (d == 0) {
            return Shapes.or(
                    sideBox(u, 0.0, 0.4, 0.0, 5.6, 0, 16),
                    sideBox(u, 0.4, 2.2, 0.0, 4.4, 0, 16),
                    sideBox(u, 2.2, 7.4, 0.0, 2.4, 2.6, 13.4),
                    sideBox(u, 6.3, 7.6, 2.2, 2.8, 2.2, 13.8)
            );
        }
        return Shapes.or(
                cornerBox(u, d, 0.0, 0.4, 5.6, 5.6),
                cornerBox(u, d, 0.4, 2.2, 4.4, 4.4),
                cornerBox(u, d, 2.1, 2.9, 4.2, 4.2),
                cornerBox(u, d, 2.2, 7.35, 2.8, 1.4),
                cornerBox(u, d, 2.2, 7.35, 1.4, 2.8),
                cornerRegion(u, d, 3.2, 0.0, 3.2, 11.2, 2.9, 11.2)
        );
    }

    private static VoxelShape buildXuanbingCell(int u, int y, int d, boolean sealed) {
        if (y == -1) {
            if (u == 0 && d == 0) {
                return Block.box(0, 10.2, 0, 16, 14.4, 16);
            }
            if (u == 0 && d == -1) {
                return Shapes.or(
                        Block.box(3.6, 10.2, 13.5, 12.4, 11.6, 16),
                        Block.box(2.8, 11.6, 11.5, 13.2, 13.5, 16),
                        Block.box(0.0, 11.6, 13.5, 16.0, 13.5, 16),
                        Block.box(3.85, 8.0, 10.05, 4.95, 10.2, 11.15),
                        Block.box(11.05, 7.6, 10.05, 12.15, 10.2, 11.15),
                        Block.box(0.0, 13.5, 10.4, 16.0, 15.3, 16.0),
                        Block.box(3.0, 14.0, 9.5, 13.0, 15.6, 10.6),
                        Block.box(0.0, 15.3, 10.4, 3.6, 16.0, 13.1),
                        Block.box(12.4, 15.3, 10.4, 16.0, 16.0, 13.1)
                );
            }
            if (u == 0 && d == 1) {
                return Shapes.or(
                        Block.box(3.6, 10.2, 0, 12.4, 11.6, 2.5),
                        Block.box(2.8, 11.6, 0, 13.2, 13.5, 4.5),
                        Block.box(0.0, 11.6, 0, 16.0, 13.5, 2.5),
                        Block.box(2.95, 7.4, 4.45, 4.05, 10.2, 5.55),
                        Block.box(11.95, 7.8, 4.45, 13.05, 10.2, 5.55),
                        Block.box(0.0, 13.5, 0.0, 16.0, 16.0, 5.8)
                );
            }
            if (d == 0) {
                return Shapes.or(
                        sideBox(u, 10.2, 11.6, 0.0, 2.5, 3.6, 12.4),
                        sideBox(u, 11.6, 13.5, 0.0, 4.5, 2.8, 13.2),
                        sideBox(u, 11.6, 13.5, 0.0, 2.5, 0.0, 16.0),
                        sideBox(u, 7.2, 10.2, 4.65, 5.75, 1.95, 3.05),
                        sideBox(u, 7.2, 10.2, 4.65, 5.75, 12.95, 14.05),
                        sideBox(u, 13.5, 16.0, 0.0, 5.8, 0.0, 16.0),
                        sideBox(u, 14.2, 16.0, 10.6, 11.8, 7.4, 8.6)
                );
            }
            // 4 carved jade corner legs + stepped octagonal bevels
            return Shapes.or(
                    cornerRegion(u, d, 0.9, 0.0, 0.9, 6.1, 2.0, 6.1),
                    cornerRegion(u, d, 0.9, 1.8, 0.9, 4.3, 5.8, 4.3),
                    cornerRegion(u, d, 1.1, 5.6, 1.1, 5.7, 10.2, 5.7),
                    cornerBox(u, d, 9.2, 13.8, 4.0, 4.0),
                    cornerBox(u, d, 11.6, 13.5, 2.4, 1.4),
                    cornerBox(u, d, 11.6, 13.5, 1.4, 2.4),
                    cornerBox(u, d, 13.5, 16.0, 4.4, 2.9),
                    cornerBox(u, d, 13.5, 16.0, 2.9, 4.4)
            );
        }
        if (y == 0) {
            if (u == 0 && d == 0) {
                return Block.box(0, 10.6, 0, 16, 16.0, 16);
            }
            if (u == 0 && d == -1) {
                VoxelShape cell = Shapes.or(
                        Block.box(0, 0, 10.4, 2.2, 9.8, 13.1),
                        Block.box(13.8, 0, 10.4, 16, 9.8, 13.1),
                        Block.box(0.8, 0, 9.5, 2.4, 9.8, 10.6),
                        Block.box(13.6, 0, 9.5, 15.2, 9.8, 10.6),
                        Block.box(3.0, 9.6, 9.5, 13.0, 11.2, 10.6),
                        Block.box(0, 9.8, 10.4, 16, 11.6, 13.1),
                        Block.box(0, 10.6, 12.8, 16, 11.6, 16),
                        Block.box(0, 11.6, 10.9, 16, 13.5, 16),
                        Block.box(0, 13.5, 12.6, 16, 16.0, 16)
                );
                return sealed ? Shapes.or(cell, sealedWindowPane()) : cell;
            }
            if (u == 0 && d == 1) {
                return Shapes.or(
                        Block.box(0, 0, 0, 16, 11.6, 5.8),
                        Block.box(0, 11.6, 0, 16, 13.5, 5.1),
                        Block.box(0, 13.5, 0, 16, 16.0, 3.4)
                );
            }
            if (d == 0) {
                return Shapes.or(
                        sideBox(u, 0.0, 11.6, 0.0, 5.8, 0.0, 16.0),
                        sideBox(u, 11.6, 13.5, 0.0, 5.1, 0.0, 16.0),
                        sideBox(u, 13.5, 16.0, 0.0, 3.4, 0.0, 16.0),
                        sideBox(u, 2.4, 5.4, 5.2, 11.8, 5.8, 10.2),
                        sideBox(u, 5.0, 12.2, 9.4, 12.6, 5.9, 10.1),
                        sideBox(u, 11.8, 16.0, 10.4, 13.6, 5.9, 10.1),
                        sideBox(u, 13.8, 16.0, 13.4, 14.6, 7.4, 8.6),
                        sideBox(u, 0.0, 2.5, 10.6, 11.8, 7.4, 8.6)
                );
            }
            return Shapes.or(
                    cornerBox(u, d, 0.0, 11.6, 4.4, 2.9),
                    cornerBox(u, d, 0.0, 11.6, 2.9, 4.4),
                    cornerBox(u, d, 11.6, 13.5, 3.6, 1.8),
                    cornerBox(u, d, 11.6, 13.5, 1.8, 3.6),
                    cornerBox(u, d, 13.5, 16.0, 1.8, 1.0),
                    cornerBox(u, d, 13.5, 16.0, 1.0, 1.8)
            );
        }
        // y == +1: frost lid + spire finial (max y = 12.8 -> Y = 28.8) + flaring ice ears
        if (u == 0 && d == 0) {
            return Shapes.or(
                    Block.box(0.0, 0.0, 0.0, 16.0, 5.0, 16.0),
                    Block.box(1.4, 5.0, 5.2, 14.6, 6.8, 10.8),
                    Block.box(5.2, 5.0, 1.4, 10.8, 6.8, 14.6),
                    Block.box(3.3, 5.0, 3.3, 12.7, 6.8, 12.7),
                    Block.box(5.2, 6.8, 5.2, 10.8, 8.0, 10.8),
                    Block.box(5.9, 8.0, 5.9, 10.1, 10.8, 10.1),
                    Block.box(4.9, 10.8, 4.9, 11.1, 12.8, 11.1)
            );
        }
        if (u == 0) {
            double c1 = d == -1 ? 12.6 : 0.0;
            double c2 = d == -1 ? 16.0 : 3.4;
            double l1 = d == -1 ? 11.8 : 0.0;
            double l2 = d == -1 ? 16.0 : 4.2;
            double t1 = d == -1 ? 14.4 : 0.0;
            double t2 = d == -1 ? 16.0 : 1.6;
            return Shapes.or(
                    Block.box(0.0, 0.0, c1, 16.0, 0.2, c2),
                    Block.box(0.0, 0.2, l1, 16.0, 2.6, l2),
                    Block.box(1.6, 2.6, t1, 14.4, 5.0, t2)
            );
        }
        if (d == 0) {
            return Shapes.or(
                    sideBox(u, 0.0, 0.2, 0.0, 3.4, 0.0, 16.0),
                    sideBox(u, 0.2, 2.6, 0.0, 4.2, 0.0, 16.0),
                    sideBox(u, 2.6, 5.0, 0.0, 1.6, 1.6, 14.4),
                    sideBox(u, 0.0, 2.2, 10.4, 13.6, 5.9, 10.1),
                    sideBox(u, 1.6, 4.6, 11.2, 15.6, 5.8, 10.2),
                    sideBox(u, 0.0, 1.6, 13.4, 14.6, 7.4, 8.6)
            );
        }
        return cornerBox(u, d, 0.2, 2.6, 1.0, 1.0);
    }

    private static VoxelShape buildJiuxiaoCell(int u, int y, int d, boolean sealed) {
        if (y == -1) {
            if (u == 0 && d == 0) {
                return Block.box(0, 0.0, 0, 16, 14.4, 16);
            }
            if (u == 0 && d == -1) {
                return Shapes.or(
                        Block.box(0.0, 0.0, 6.0, 16.0, 3.8, 16.0),
                        Block.box(0.0, 3.8, 8.6, 16.0, 7.8, 16.0),
                        Block.box(0.0, 7.8, 10.2, 16.0, 13.5, 16.0),
                        Block.box(0.0, 13.5, 10.2, 16.0, 15.3, 16.0),
                        Block.box(0.0, 15.3, 10.2, 3.6, 16.0, 13.1),
                        Block.box(12.4, 15.3, 10.2, 16.0, 16.0, 13.1)
                );
            }
            if (u == 0 && d == 1) {
                return Shapes.or(
                        Block.box(0.0, 0.0, 0.0, 16.0, 3.8, 10.0),
                        Block.box(0.0, 3.8, 0.0, 16.0, 7.8, 7.4),
                        Block.box(0.0, 7.8, 0.0, 16.0, 13.5, 5.8),
                        Block.box(0.0, 13.5, 0.0, 16.0, 16.0, 5.8),
                        Block.box(2.0, 15.4, 5.7, 14.0, 16.0, 6.6)
                );
            }
            if (d == 0) {
                return Shapes.or(
                        sideBox(u, 0.0, 3.8, 0.0, 10.0, 0.0, 16.0),
                        sideBox(u, 3.8, 7.8, 0.0, 7.4, 0.0, 16.0),
                        sideBox(u, 7.8, 13.5, 0.0, 5.8, 0.0, 16.0),
                        sideBox(u, 13.5, 16.0, 0.0, 5.8, 0.0, 16.0),
                        sideBox(u, 15.4, 16.0, 5.7, 6.6, 2.0, 14.0)
                );
            }
            // Stepped altar corner + 45-deg buttresses + corner pillars
            return Shapes.or(
                    cornerBox(u, d, 0.0, 3.8, 10.0, 10.0),
                    cornerBox(u, d, 3.8, 7.8, 7.4, 7.4),
                    cornerBox(u, d, 7.8, 13.5, 5.8, 5.8),
                    cornerRegion(u, d, 4.2, 0.2, 6.2, 9.6, 7.6, 11.6),
                    cornerRegion(u, d, 6.2, 0.2, 4.2, 11.6, 7.6, 9.6),
                    cornerBox(u, d, 13.5, 16.0, 6.2, 6.2)
            );
        }
        if (y == 0) {
            if (u == 0 && d == 0) {
                return Block.box(0, 10.6, 0, 16, 16.0, 16);
            }
            if (u == 0 && d == -1) {
                VoxelShape cell = Shapes.or(
                        Block.box(0.0, 0.0, 10.2, 2.2, 9.8, 13.1),
                        Block.box(13.8, 0.0, 10.2, 16.0, 9.8, 13.1),
                        Block.box(2.2, 0.0, 9.8, 4.4, 2.4, 11.4),
                        Block.box(11.6, 0.0, 9.8, 13.8, 2.4, 11.4),
                        Block.box(2.2, 6.8, 9.8, 4.4, 9.8, 11.4),
                        Block.box(11.6, 6.8, 9.8, 13.8, 9.8, 11.4),
                        Block.box(0.0, 9.8, 10.2, 16.0, 12.2, 13.1),
                        Block.box(0.0, 10.6, 12.8, 16.0, 11.6, 16.0),
                        Block.box(0.0, 11.6, 10.4, 16.0, 14.4, 16.0),
                        Block.box(0.0, 14.4, 12.8, 16.0, 16.0, 16.0)
                );
                return sealed ? Shapes.or(cell, sealedWindowPane()) : cell;
            }
            if (u == 0 && d == 1) {
                return Shapes.or(
                        Block.box(0.0, 0.0, 0.0, 16.0, 12.2, 5.8),
                        Block.box(2.0, 0.0, 5.7, 14.0, 9.8, 6.6),
                        Block.box(0.0, 11.6, 0.0, 16.0, 14.4, 5.6),
                        Block.box(0.0, 14.4, 0.0, 16.0, 16.0, 3.2)
                );
            }
            if (d == 0) {
                return Shapes.or(
                        sideBox(u, 0.0, 12.2, 0.0, 5.8, 0.0, 16.0),
                        sideBox(u, 0.0, 9.8, 5.7, 6.6, 2.0, 14.0),
                        sideBox(u, 11.6, 14.4, 0.0, 5.6, 0.0, 16.0),
                        sideBox(u, 14.4, 16.0, 0.0, 3.2, 0.0, 16.0)
                );
            }
            return Shapes.or(
                    cornerBox(u, d, 0.0, 13.4, 6.2, 6.2),
                    cornerBox(u, d, 11.6, 14.4, 5.6, 5.6),
                    cornerBox(u, d, 14.4, 16.0, 3.2, 3.2),
                    cornerRegion(u, d, 3.0, 11.4, 3.0, 8.2, 16.0, 8.2),
                    cornerRegion(u, d, 5.5, 14.4, 5.5, 9.3, 16.0, 9.3),
                    cornerRegion(u, d, 0.2, 13.4, 0.2, 5.0, 16.0, 5.0)
            );
        }
        // y == +1: central thunder conductor + 4 corner obsidian horns (cardinal top edges open)
        if (u == 0 && d == 0) {
            return Shapes.or(
                    Block.box(3.6, 0.0, 3.6, 12.4, 1.4, 12.4),
                    Block.box(5.4, 1.2, 5.4, 10.6, 2.8, 10.6)
            );
        }
        if (u == 0 || d == 0) {
            return Shapes.empty();
        }
        return Shapes.or(
                cornerRegion(u, d, 3.0, 0.0, 3.0, 8.2, 0.4, 8.2),
                cornerRegion(u, d, 5.5, 0.0, 5.5, 9.3, 2.8, 9.3),
                cornerRegion(u, d, 4.0, 0.2, 4.0, 7.6, 6.0, 7.6),
                cornerRegion(u, d, 3.8, 5.8, 3.8, 5.8, 10.2, 5.8)
        );
    }

    private static VoxelShape sealedWindowPane() {
        return Block.box(2.2, 0.0, 11.2, 13.8, 9.8, 12.5);
    }

    private static VoxelShape sideBox(int u, double y1, double y2, double reachIn, double reachOut, double z1, double z2) {
        double x1 = u == 1 ? 16.0 - reachOut : reachIn;
        double x2 = u == 1 ? 16.0 - reachIn : reachOut;
        return Block.box(x1, y1, z1, x2, y2, z2);
    }

    private static VoxelShape inwardBox(int u, int d, double underY1, double underY2,
                                        double underReach, double bodyReach, double bodyMaxY) {
        VoxelShape base = u == 0
                ? (d == -1 ? Block.box(0, underY2, 16.0 - bodyReach, 16, bodyMaxY, 16.0)
                : Block.box(0, underY2, 0, 16, bodyMaxY, bodyReach))
                : (u == 1 ? Block.box(16.0 - bodyReach, underY2, 0, 16.0, bodyMaxY, 16)
                : Block.box(0, underY2, 0, bodyReach, bodyMaxY, 16));
        VoxelShape under = u == 0
                ? (d == -1 ? Block.box(2.0, underY1, 16.0 - underReach, 14.0, underY2, 16.0)
                : Block.box(2.0, underY1, 0, 14.0, underY2, underReach))
                : (u == 1 ? Block.box(16.0 - underReach, underY1, 2.0, 16.0, underY2, 14.0)
                : Block.box(0, underY1, 2.0, underReach, underY2, 14.0));
        return Shapes.or(base, under);
    }

    private static VoxelShape cardinalLegFoot(int u, int d) {
        if (u == 0) {
            double zStart = d == -1 ? 8.6 : 1.4;
            double zEnd = d == -1 ? 14.6 : 7.4;
            double kStart = d == -1 ? 10.2 : 1.6;
            double kEnd = d == -1 ? 14.4 : 5.8;
            return Shapes.or(
                    Block.box(5.8, 0.0, zStart, 10.2, 4.0, zEnd),
                    Block.box(5.3, 4.0, kStart, 10.7, 13.5, kEnd)
            );
        }
        double xStart = u == 1 ? 8.6 : 1.4;
        double xEnd = u == 1 ? 14.6 : 7.4;
        double kStart = u == 1 ? 10.2 : 1.6;
        double kEnd = u == 1 ? 14.4 : 5.8;
        return Shapes.or(
                Block.box(xStart, 0.0, 5.8, xEnd, 4.0, 10.2),
                Block.box(kStart, 4.0, 5.3, kEnd, 13.5, 10.7)
        );
    }

    private static VoxelShape cornerBox(int u, int d, double y1, double y2, double reachX, double reachZ) {
        return cornerRegion(u, d, 0.0, y1, 0.0, reachX, y2, reachZ);
    }

    /**
     * Symmetric box in a diagonal corner cell using outward distances from the central block edge.
     */
    private static VoxelShape cornerRegion(int u, int d,
                                           double distX1, double y1, double distZ1,
                                           double distX2, double y2, double distZ2) {
        double x1 = u == 1 ? 16.0 - distX2 : distX1;
        double x2 = u == 1 ? 16.0 - distX1 : distX2;
        double z1 = d == -1 ? 16.0 - distZ2 : distZ1;
        double z2 = d == -1 ? 16.0 - distZ1 : distZ2;
        return Block.box(x1, y1, z1, x2, y2, z2);
    }

    private static VoxelShape rotateShape(Direction from, Direction to, VoxelShape shape) {
        if (shape.isEmpty()) {
            return shape;
        }
        VoxelShape[] buffer = new VoxelShape[]{shape, Shapes.empty()};
        int times = (to.get2DDataValue() - from.get2DDataValue() + 4) % 4;
        for (int i = 0; i < times; i++) {
            buffer[0].forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> buffer[1] = Shapes.or(
                    buffer[1],
                    Shapes.box(1.0 - maxZ, minY, minX, 1.0 - minZ, maxY, maxX)
            ));
            buffer[0] = buffer[1];
            buffer[1] = Shapes.empty();
        }
        return buffer[0];
    }
}
