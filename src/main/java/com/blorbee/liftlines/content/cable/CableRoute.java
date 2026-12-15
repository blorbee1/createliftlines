package com.blorbee.liftlines.content.cable;

import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.config.ServerConfig;
import com.blorbee.liftlines.compat.simulated.SimulatedHelper;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.UUID;
import dev.ryanhcode.sable.Sable;
import com.blorbee.liftlines.content.tower_sheave.TowerSheaveBlock;
import com.blorbee.liftlines.content.tower_sheave.TowerSheaveBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class CableRoute {
    private static final int MAX_ROW_EXTENSION = 128;

    public static double radius(Level level, BlockPos wheel) {
        return level.getBlockState(wheel).getBlock() instanceof com.blorbee.liftlines.content.cable_wheel.CableWheelBlock block
            ? block.getCableRadius() : CableWheelBlockEntity.CABLE_RADIUS;
    }

    public record Pair(BlockPos left, BlockPos right, int leftNegative, int leftPositive, int rightNegative, int rightPositive, List<BlockPos> missing, @Nullable UUID subLevelId) {
        public Pair(BlockPos left, BlockPos right, int leftNegative, int leftPositive, int rightNegative, int rightPositive, List<BlockPos> missing) {
            this(left, right, leftNegative, leftPositive, rightNegative, rightPositive, missing, null);
        }

        public Pair(BlockPos left, BlockPos right, int leftNegative, int leftPositive, int rightNegative, int rightPositive) {
            this(left, right, leftNegative, leftPositive, rightNegative, rightPositive, List.of());
        }

        public Pair(BlockPos left, BlockPos right) {
            this(left, right, 0, 0, 0, 0);
        }

        public Direction rowDirection() {
            return left.getX() != right.getX() ? Direction.SOUTH : Direction.EAST;
        }

        public List<BlockPos> row(boolean leftSide) {
            BlockPos anchor = leftSide ? left : right;
            int negative = leftSide ? leftNegative : rightNegative;
            int positive = leftSide ? leftPositive : rightPositive;

            Direction direction = rowDirection();
            List<BlockPos> result = new ArrayList<>();
            for (int i = -negative; i <= positive; i++)
                if (!missing.contains(anchor.relative(direction, i)))
                    result.add(anchor.relative(direction, i));

            return result;
        }

        public Pair without(BlockPos pos) {
            List<BlockPos> removed = new ArrayList<>(missing);
            if (!removed.contains(pos))
                removed.add(pos.immutable());
            return new Pair(left, right, leftNegative, leftPositive, rightNegative, rightPositive, List.copyOf(removed), subLevelId);
        }

        public boolean contains(BlockPos pos) {
            return row(true).contains(pos) || row(false).contains(pos);
        }

        public Vector3d center() {
            List<BlockPos> a = row(true);
            List<BlockPos> b = row(false);
            Vector3d center = sheaveCenter(a.getFirst()).add(sheaveCenter(a.getLast())).add(sheaveCenter(b.getFirst())).add(sheaveCenter(b.getLast()));
            return center.mul(.25);
        }

        public Vector3d edge(boolean leftSide, Vector3d direction, boolean entering) {
            Direction rowDirection = rowDirection();
            boolean positiveTravel = direction.x * rowDirection.getStepX() + direction.z * rowDirection.getStepZ() >= 0;

            List<BlockPos> positions = row(leftSide);
            BlockPos end = entering == positiveTravel ? positions.getFirst() : positions.getLast();
            return sheaveCenter(end).fma(entering ? -.45 : .45, direction);
        }
    }

    private static int rowExtent(Level level, BlockPos anchor, Direction direction, @Nullable UUID owner, @Nullable UUID subLevelId) {
        int count = 0;
        for (int i = 1; i <= MAX_ROW_EXTENSION; i++) {
            BlockPos pos = anchor.relative(direction, i);
            TowerSheaveBlockEntity sheave = SimulatedHelper.findBlockEntity(level, subLevelId, pos, TowerSheaveBlockEntity.class);
            if (sheave == null || owner != null && !sheave.isAvailable() && !sheave.belongsTo(owner))
                break;
            count = i;
        }
        return count;
    }

    public static Pair discoverRows(Level level, Pair pair, @Nullable java.util.UUID owner) {
        Direction dir = pair.rowDirection();
        List<BlockPos> missing = new ArrayList<>(pair.missing());

        missing.removeIf(pos -> {
            TowerSheaveBlockEntity sheave = SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pos, TowerSheaveBlockEntity.class);
            return sheave != null && (owner == null || sheave.isAvailable() || sheave.belongsTo(owner));
        });

        Pair restored = new Pair(pair.left(), pair.right(), pair.leftNegative(), pair.leftPositive(),
            pair.rightNegative(), pair.rightPositive(), List.copyOf(missing), pair.subLevelId());

        List<BlockPos> left = restored.row(true);
        List<BlockPos> right = restored.row(false);
        if (left.isEmpty() || right.isEmpty())
            return restored;

        int ln = pair.leftNegative() + rowExtent(level, pair.left().relative(dir, -pair.leftNegative()), dir.getOpposite(), owner, pair.subLevelId());
        int lp = pair.leftPositive() + rowExtent(level, pair.left().relative(dir, pair.leftPositive()), dir, owner, pair.subLevelId());
        int rn = pair.rightNegative() + rowExtent(level, pair.right().relative(dir, -pair.rightNegative()), dir.getOpposite(), owner, pair.subLevelId());
        int rp = pair.rightPositive() + rowExtent(level, pair.right().relative(dir, pair.rightPositive()), dir, owner, pair.subLevelId());

        return new Pair(pair.left(), pair.right(), Math.min(128, ln), Math.min(128, lp), Math.min(128, rn), Math.min(128, rp), List.copyOf(missing), pair.subLevelId());
    }

    private static List<Pair> matchingPairs(Level level, BlockPos selected, Vector3d incoming, int spacing) {
        List<Pair> candidates = new ArrayList<>();
        List<Pair> alignedCandidates = new ArrayList<>();
        if (supportAt(level, selected, TowerSheaveBlockEntity.class) == null || incoming.x * incoming.x + incoming.z * incoming.z < 1e-8)
            return candidates;

        SubLevel containing = Sable.HELPER.getContaining(level, selected);
        UUID subLevelId = containing == null ? null : containing.getUniqueId();
        Vector3d horizontal = new Vector3d(incoming.x, 0, incoming.z).normalize();
        Vector3d side = new Vector3d(-horizontal.z, 0, horizontal.x);
        for (Direction across : Direction.Plane.HORIZONTAL) {
            Direction row = across.getClockWise();
            int negative = rowExtent(level, selected, row.getOpposite(), null, subLevelId);
            int positive = rowExtent(level, selected, row, null, subLevelId);

            BlockPos anchor = null;
            for (int offset = -negative; offset <= positive; offset++) {
                BlockPos candidate = selected.relative(row, offset);
                BlockPos partner = candidate.relative(across, spacing);
                if (SimulatedHelper.findBlockEntity(level, subLevelId, partner, TowerSheaveBlockEntity.class) != null) {
                    if (anchor == null || Math.abs(offset) < Math.abs((anchor.getX() - selected.getX()) + (anchor.getZ() - selected.getZ())))
                        anchor = candidate;
                }
            }

            if (anchor == null)
                continue;

            BlockPos partner = anchor.relative(across, spacing);
            Vector3d delta = new Vector3d(partner.getX() - anchor.getX(), 0, partner.getZ() - anchor.getZ());

            Pair pair = delta.dot(side) > 0 ? new Pair(partner.immutable(), anchor.immutable()) : new Pair(anchor.immutable(), partner.immutable());
            pair = new Pair(pair.left(), pair.right(), 0, 0, 0, 0, List.of(), subLevelId);
            Pair discovered = discoverRows(level, pair, null);

            Vector3d previous = sheaveCenter(selected).sub(incoming);
            Vector3d routeDirection = discovered.center().sub(previous);
            candidates.add(discovered);
            if (routeDirection.x * routeDirection.x + routeDirection.z * routeDirection.z > 1e-8 && aligned(discovered, routeDirection))
                alignedCandidates.add(discovered);
        }

        return alignedCandidates.isEmpty() ? candidates : alignedCandidates;
    }

    @Nullable
    public static Pair findPair(Level level, BlockPos selected, Vector3d incoming, int spacing) {
        List<Pair> candidates = matchingPairs(level, selected, incoming, spacing);
        return candidates.size() == 1 ? candidates.getFirst() : null;
    }

    public enum Failure {
        SUBLEVEL_UNSUPPORTED("liftlines.cable.error.sublevel_unsupported"),
        TOO_MANY_SHEAVES("liftlines.cable.error.too_many_sheaves"),
        SHEAVE_UNAVAILABLE("liftlines.cable.error.sheave_unavailable"),
        MISSING_PARTNER("liftlines.cable.error.missing_partner"),
        AMBIGUOUS_PARTNER("liftlines.cable.error.ambiguous_partner"),
        SHEAVE_REPEATED("liftlines.cable.error.sheave_repeated"),
        SHEAVE_IN_USE("liftlines.cable.error.sheave_in_use"),
        SPAN_TOO_SHORT("liftlines.cable.error.span_too_short"),
        SPAN_TOO_LONG("liftlines.cable.error.span_too_long"),
        SPAN_TOO_STEEP("liftlines.cable.error.span_too_steep"),
        TURN_TOO_SHARP("liftlines.cable.error.turn_too_sharp"),
        SHEAVES_MISALIGNED("liftlines.cable.error.sheaves_misaligned"),
        ROUTE_CROSSES("liftlines.cable.error.route_crosses"),
        SPAN_OBSTRUCTED("liftlines.cable.error.span_obstructed");

        public final String key;
        Failure(String key) { this.key = key; }
    }

    public static Component errorMessage(String key, CableStrength strength) {
        return switch (key) {
            case "liftlines.cable.error.too_many_sheaves" -> Component.translatable(key, ServerConfig.MAX_SHEAVE_PAIRS.get());
            case "liftlines.cable.error.span_too_long" -> Component.translatable(key, strength.maxSpan());
            case "liftlines.cable.error.span_too_short" -> Component.translatable(key, ServerConfig.MIN_CABLE_SPAN.get());
            case "liftlines.cable.error.span_too_steep" -> Component.translatable(key, ServerConfig.MAX_CABLE_INCLINE.get());
            default -> Component.translatable(key);
        };
    }

    public record Validation(@Nullable List<Pair> pairs, @Nullable Failure failure) {
        public boolean valid() {
            return failure == null;
        }

        private static Validation fail(Failure reason) {
            return new Validation(null, reason);
        }
    }

    @Nullable
    public static List<Pair> validate(Level level, BlockPos first, List<BlockPos> selections, @Nullable BlockPos last, CableStrength strength) {
        return validateDetailed(level, first, selections, last, strength).pairs();
    }

    public static Validation validateDetailed(Level level, BlockPos first, List<BlockPos> selections, @Nullable BlockPos last, CableStrength strength) {
        return validateDetailed(level, first, selections, last, strength, radius(level, first), List.of());
    }

    public static Validation validateDetailed(Level level, BlockPos first, List<BlockPos> selections, @Nullable BlockPos last,
                                               CableStrength strength, double wheelRadius, List<Pair> preview) {
        boolean hasSubLevel = Sable.HELPER.getContaining(level, first) != null
            || last != null && Sable.HELPER.getContaining(level, last) != null;
        for (BlockPos selected : selections)
            hasSubLevel |= Sable.HELPER.getContaining(level, selected) != null;
        if (hasSubLevel)
            return validateSubLevelRoute(level, first, selections, last, strength);

        if (selections.size() > ServerConfig.MAX_SHEAVE_PAIRS.get())
            return Validation.fail(Failure.TOO_MANY_SHEAVES);

        List<Pair> result = new ArrayList<>();
        Set<BlockPos> used = new HashSet<>();
        Vector3d previous = wheelCenter(first);
        Vector3d priorDirection = null;
        for (BlockPos selected : selections) {
            Pair pair = result.size() < preview.size() ? preview.get(result.size()) : null;
            if (pair == null || level.isLoaded(selected) && level.isLoaded(pair.left()) && level.isLoaded(pair.right())) {
                int spacing = (int) Math.round(wheelRadius * 2);
                Vector3d guess = sheaveCenter(selected).sub(previous);
                Failure pairing = pairFailure(level, selected, spacing, guess);

                if (pairing != null)
                    return Validation.fail(pairing);
                pair = findPair(level, selected, guess, spacing);
            }

            if (pair == null)
                return Validation.fail(Failure.SPAN_TOO_SHORT);

            for (BlockPos pos : pair.row(true)) {
                if (!used.add(pos))
                    return Validation.fail(Failure.SHEAVE_REPEATED);
                if ((!level.isClientSide || level.isLoaded(pos)) && sheaveInUse(level, pos))
                    return Validation.fail(Failure.SHEAVE_IN_USE);
            }

            for (BlockPos pos : pair.row(false)) {
                if (!used.add(pos))
                    return Validation.fail(Failure.SHEAVE_REPEATED);
                if ((!level.isClientSide || level.isLoaded(pos)) && sheaveInUse(level, pos))
                    return Validation.fail(Failure.SHEAVE_IN_USE);
            }

            Vector3d next = pair.center();
            Vector3d delta = new Vector3d(next).sub(previous);
            Failure spanError = spanFailure(delta, strength);

            if (spanError != null)
                return Validation.fail(spanError);
            if (!validTurn(priorDirection, delta))
                return Validation.fail(Failure.TURN_TOO_SHARP);
            if (!result.isEmpty() && !aligned(result.getLast(), delta))
                return Validation.fail(Failure.SHEAVES_MISALIGNED);
            if (!aligned(pair, delta))
                return Validation.fail(Failure.SHEAVES_MISALIGNED);

            result.add(pair);
            previous = next;
            priorDirection = delta;
        }

        if (last != null) {
            Vector3d delta = wheelCenter(last).sub(previous);
            Failure spanError = spanFailure(delta, strength);

            if (spanError != null)
                return Validation.fail(spanError);
            if (!validTurn(priorDirection, delta))
                return Validation.fail(Failure.TURN_TOO_SHARP);
            if (!result.isEmpty() && !aligned(result.getLast(), delta))
                return Validation.fail(Failure.SHEAVES_MISALIGNED);
        }

        List<Vector3d> centers = new ArrayList<>();
        centers.add(wheelCenter(first));

        for (Pair pair : result)
            centers.add(pair.center());
        if (last != null)
            centers.add(wheelCenter(last));

        for (int i = 1; i < centers.size(); i++) {
            for (int j = i + 2; j < centers.size(); j++) {
                if (intersects(centers.get(i - 1), centers.get(i), centers.get(j - 1), centers.get(j)))
                    return Validation.fail(Failure.ROUTE_CROSSES);
            }
        }

        if (last != null || !result.isEmpty()) {
            Vector3d endPoint = last == null ? new Vector3d(result.getLast().center()).add(new Vector3d(priorDirection).normalize().mul(8)) : wheelCenter(last);
            BlockPos end = last == null ? BlockPos.containing(endPoint.x, endPoint.y, endPoint.z) : last;

            if (last != null && !validSpanGeometry(first, last, result, wheelRadius))
                return Validation.fail(Failure.SPAN_TOO_SHORT);

            Spans spans = spans(first, end, result, wheelRadius);
            int count = last == null ? spans.left().size() - 1 : spans.left().size();

            for (int i = 0; i < count; i++) {
                Failure left = spanClearance(level, spans.left().get(i), first, last);
                if (left != null)
                    return Validation.fail(left);

                Failure right = spanClearance(level, spans.right().get(i), first, last);
                if (right != null)
                    return Validation.fail(right);
            }
        }

        return new Validation(List.copyOf(result), null);
    }

    private static Validation validateSubLevelRoute(Level level, BlockPos first, List<BlockPos> selections,
                                                      @Nullable BlockPos last, CableStrength strength) {
        if (selections.size() > ServerConfig.MAX_SHEAVE_PAIRS.get())
            return Validation.fail(Failure.TOO_MANY_SHEAVES);

        CableWheelBlockEntity firstWheel = supportAt(level, first, CableWheelBlockEntity.class);
        CableWheelBlockEntity lastWheel = last == null ? null : supportAt(level, last, CableWheelBlockEntity.class);
        if (firstWheel == null || last != null && lastWheel == null)
            return Validation.fail(Failure.SHEAVE_UNAVAILABLE);

        List<Pair> route = new ArrayList<>();
        Set<BlockPos> used = new HashSet<>();
        List<Vector3d> centers = new ArrayList<>();
        Vector3d previous = worldPosition(firstWheel, wheelCenter(first));
        centers.add(new Vector3d(previous));
        Vector3d priorDirection = null;

        int spacing = (int) Math.round(firstWheel.getCableRadius() * 2);
        for (BlockPos selected : selections) {
            TowerSheaveBlockEntity selectedSheave = supportAt(level, selected, TowerSheaveBlockEntity.class);
            if (selectedSheave == null)
                return Validation.fail(Failure.SHEAVE_UNAVAILABLE);

            Vector3d selectedWorld = worldPosition(selectedSheave, sheaveCenter(selected));
            Vector3d worldGuess = selectedWorld.sub(previous);
            Vec3 local = SimulatedHelper.toContainingLocalDirection(selectedSheave, new Vec3(worldGuess.x, worldGuess.y, worldGuess.z));
            Vector3d localGuess = new Vector3d(local.x, local.y, local.z);
            Failure pairing = pairFailure(level, selected, spacing, localGuess);

            if (pairing != null)
                return Validation.fail(pairing);

            Pair pair = findPair(level, selected, localGuess, spacing);
            if (pair == null)
                return Validation.fail(Failure.MISSING_PARTNER);

            for (boolean left : new boolean[] {true, false}) {
                for (BlockPos pos : pair.row(left)) {
                    if (!used.add(pos))
                        return Validation.fail(Failure.SHEAVE_REPEATED);

                    TowerSheaveBlockEntity sheave = SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pos, TowerSheaveBlockEntity.class);
                    if (sheave == null || !sheave.isAvailable())
                        return Validation.fail(Failure.SHEAVE_IN_USE);
                }
            }

            Vector3d next = worldPairCenter(level, pair);
            Vector3d delta = new Vector3d(next).sub(previous);
            Failure span = spanFailure(delta, strength);

            if (span != null)
                return Validation.fail(span);
            if (!validTurn(priorDirection, delta))
                return Validation.fail(Failure.TURN_TOO_SHARP);
            if (!route.isEmpty() && !worldAligned(level, route.getLast(), delta) || !worldAligned(level, pair, delta))
                return Validation.fail(Failure.SHEAVES_MISALIGNED);

            route.add(pair);
            previous = next;
            priorDirection = delta;
            centers.add(new Vector3d(next));
        }

        if (lastWheel != null) {
            Vector3d end = worldPosition(lastWheel, wheelCenter(last));
            Vector3d delta = new Vector3d(end).sub(previous);
            Failure span = spanFailure(delta, strength);

            if (span != null)
                return Validation.fail(span);
            if (!validTurn(priorDirection, delta))
                return Validation.fail(Failure.TURN_TOO_SHARP);
            if (!route.isEmpty() && !worldAligned(level, route.getLast(), delta))
                return Validation.fail(Failure.SHEAVES_MISALIGNED);

            centers.add(end);
        }

        for (int i = 1; i < centers.size(); i++)
            for (int j = i + 2; j < centers.size(); j++)
                if (intersects(centers.get(i - 1), centers.get(i), centers.get(j - 1), centers.get(j)))
                    return Validation.fail(Failure.ROUTE_CROSSES);

        if (lastWheel != null || !route.isEmpty()) {
            Spans spans = lastWheel == null
                ? worldPartialSpans(level, firstWheel, route, firstWheel.getCableRadius())
                : worldSpans(level, firstWheel, lastWheel, route, firstWheel.getCableRadius());

            int count = lastWheel == null ? spans.left().size() - 1 : spans.left().size();
            for (int i = 0; i < count; i++) {
                Vector3d forward = new Vector3d(centers.get(i + 1)).sub(centers.get(i));
                for (Span span : List.of(spans.left().get(i), spans.right().get(i))) {
                    Vector3d delta = new Vector3d(span.end()).sub(span.start());
                    if (!delta.isFinite() || delta.length() < .001 || delta.length() > 256 || delta.dot(forward) <= .001)
                        return Validation.fail(Failure.SPAN_TOO_SHORT);

                    Failure clearance = worldSpanClearance(level, span, first, last);
                    if (clearance != null)
                        return Validation.fail(clearance);
                }
            }
        }

        return new Validation(List.copyOf(route), null);
    }

    @Nullable
    private static <T extends net.minecraft.world.level.block.entity.BlockEntity> T supportAt(Level level, BlockPos pos, Class<T> type) {
        SubLevel subLevel = Sable.HELPER.getContaining(level, pos);
        return SimulatedHelper.findBlockEntity(level, subLevel == null ? null : subLevel.getUniqueId(), pos, type);
    }

    private static boolean worldAligned(Level level, Pair pair, Vector3d worldDirection) {
        TowerSheaveBlockEntity sheave = SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pair.row(true).getFirst(), TowerSheaveBlockEntity.class);
        if (sheave == null)
            return false;

        Vec3 local = SimulatedHelper.toContainingLocalDirection(sheave, new Vec3(worldDirection.x, worldDirection.y, worldDirection.z));
        return aligned(pair, new Vector3d(local.x, local.y, local.z));
    }

    @Nullable
    private static Failure worldSpanClearance(Level level, Span span, BlockPos first, @Nullable BlockPos last) {
        Vector3d delta = new Vector3d(span.end()).sub(span.start());
        int count = Math.max(1, (int) Math.ceil(delta.length() * 4));
        for (int i = 0; i <= count; i++) {
            Vector3d point = new Vector3d(span.start()).fma((double) i / count, delta);
            BlockPos worldPos = BlockPos.containing(point.x, point.y, point.z);
            if (level.isClientSide && !level.isLoaded(worldPos))
                continue;

            Vec3 world = new Vec3(point.x, point.y, point.z);
            Boolean blocked = Sable.HELPER.runIncludingSubLevels(level, world, Boolean.TRUE, null, (subLevel, localPos) -> {
                BlockState state = level.getBlockState(localPos);
                if (state.getBlock() instanceof com.blorbee.liftlines.content.cable_wheel.CableWheelPartBlock) {
                    BlockPos wheel = com.blorbee.liftlines.content.cable_wheel.CableWheelPartBlock.getWheelPos(localPos, state);
                    if (wheel.equals(first) || wheel.equals(last))
                        return null;
                }

                Vec3 localPoint = subLevel == null ? world : subLevel.logicalPose().transformPositionInverse(world);
                Vec3 offset = localPoint.subtract(Vec3.atLowerCornerOf(localPos));
                for (AABB box : state.getCollisionShape(level, localPos).toAabbs())
                    if (box.contains(offset))
                        return Boolean.TRUE;

                return null;
            });

            if (Boolean.TRUE.equals(blocked))
                return Failure.SPAN_OBSTRUCTED;
        }

        return null;
    }

    @Nullable
    private static Failure pairFailure(Level level, BlockPos selected, int spacing, Vector3d incoming) {
        if (supportAt(level, selected, TowerSheaveBlockEntity.class) == null)
            return Failure.SHEAVE_UNAVAILABLE;

        List<Pair> candidates = matchingPairs(level, selected, incoming, spacing);
        if (candidates.size() > 1)
            return Failure.AMBIGUOUS_PARTNER;
        if (candidates.isEmpty())
            return Failure.MISSING_PARTNER;

        return null;
    }

    private static boolean aligned(Pair pair, Vector3d direction) {
        Vector3d across = new Vector3d(pair.left().getX() - pair.right().getX(), 0, pair.left().getZ() - pair.right().getZ()).normalize();
        return Math.abs(across.dot(new Vector3d(direction.x, 0, direction.z).normalize())) <= Math.sin(Math.toRadians(ServerConfig.MAX_SHEAVE_ALIGNMENT.get()));
    }

    @Nullable
    private static Failure spanFailure(Vector3d delta, CableStrength strength) {
        double horizontalSquared = delta.x * delta.x + delta.z * delta.z;
        double minimum = ServerConfig.MIN_CABLE_SPAN.get();

        if (delta.length() < minimum || horizontalSquared < minimum * minimum)
            return Failure.SPAN_TOO_SHORT;
        if (delta.length() > strength.maxSpan())
            return Failure.SPAN_TOO_LONG;

        double incline = Math.tan(Math.toRadians(ServerConfig.MAX_CABLE_INCLINE.get()));
        if (delta.y * delta.y > horizontalSquared * incline * incline)
            return Failure.SPAN_TOO_STEEP;

        return null;
    }

    private static boolean sheaveInUse(Level level, BlockPos pos) {
        return !(level.getBlockEntity(pos) instanceof TowerSheaveBlockEntity sheave) || !sheave.isAvailable();
    }

    @Nullable
    private static Failure spanClearance(Level level, Span span, BlockPos first, @Nullable BlockPos last) {
        Vector3d delta = new Vector3d(span.end()).sub(span.start());
        int count = Math.max(1, (int) Math.ceil(delta.length() * 4));

        for (int i = 0; i <= count; i++) {
            Vector3d point = new Vector3d(span.start()).fma((double) i / count, delta);
            BlockPos pos = BlockPos.containing(point.x, point.y, point.z);

            if (level.isClientSide && !level.isLoaded(pos))
                continue;

            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof com.blorbee.liftlines.content.cable_wheel.CableWheelPartBlock) {
                BlockPos owner = com.blorbee.liftlines.content.cable_wheel.CableWheelPartBlock.getWheelPos(pos, state);
                if (owner.equals(first) || owner.equals(last))
                    continue;
            }

            Vec3 local = new Vec3(point.x - pos.getX(), point.y - pos.getY(), point.z - pos.getZ());
            for (AABB box : state.getCollisionShape(level, pos).toAabbs()) {
                if (box.contains(local))
                    return Failure.SPAN_OBSTRUCTED;
            }
        }
        return null;
    }

    private static boolean intersects(Vector3d a, Vector3d b, Vector3d c, Vector3d d) {
        double abC = cross(a, b, c), abD = cross(a, b, d);
        double cdA = cross(c, d, a), cdB = cross(c, d, b);
        return abC * abD <= 0 && cdA * cdB <= 0
            && Math.max(Math.min(a.x, b.x), Math.min(c.x, d.x)) <= Math.min(Math.max(a.x, b.x), Math.max(c.x, d.x))
            && Math.max(Math.min(a.z, b.z), Math.min(c.z, d.z)) <= Math.min(Math.max(a.z, b.z), Math.max(c.z, d.z));
    }

    private static double cross(Vector3d a, Vector3d b, Vector3d c) {
        return (b.x - a.x) * (c.z - a.z) - (b.z - a.z) * (c.x - a.x);
    }

    private static boolean validTurn(@Nullable Vector3d before, Vector3d after) {
        return before == null || new Vector3d(before.x, 0, before.z).normalize().dot(new Vector3d(after.x, 0, after.z).normalize()) >= Math.cos(Math.toRadians(ServerConfig.MAX_CABLE_TURN.get()));
    }

    public static int cableCost(BlockPos first, BlockPos last, List<Pair> sheaves, double radius) {
        Spans route = spans(first, last, sheaves, radius);
        List<Vector3d> left = new ArrayList<>();
        List<Vector3d> right = new ArrayList<>();

        for (Span span : route.left()) {
            left.add(span.start());
            left.add(span.end());
        }
        for (Span span : route.right()) {
            right.add(span.start());
            right.add(span.end());
        }

        double length = CablePath.create(first, last, sheaves, left, right, radius).length();
        return (int) Math.max(1, Math.round(length / ServerConfig.CABLE_LENGTH_PER_ITEM.get()));
    }

    public static int cableCost(Level level, CableWheelBlockEntity first, CableWheelBlockEntity last, List<Pair> sheaves) {
        Spans route = worldSpans(level, first, last, sheaves, first.getCableRadius());
        List<Vector3d> left = new ArrayList<>();
        List<Vector3d> right = new ArrayList<>();

        for (Span span : route.left()) {
            left.add(span.start());
            left.add(span.end());
        }
        for (Span span : route.right()) {
            right.add(span.start());
            right.add(span.end());
        }

        double length = CablePath.createWorld(level, first, last, sheaves, left, right, first.getCableRadius()).length();
        return (int) Math.max(1, Math.round(length / ServerConfig.CABLE_LENGTH_PER_ITEM.get()));
    }

    public record Span(Vector3d start, Vector3d end) {}
    public record Spans(List<Span> left, List<Span> right) {}

    public static boolean validSpanGeometry(BlockPos first, BlockPos last, List<Pair> sheaves, double radius) {
        List<Vector3d> centers = new ArrayList<>();
        centers.add(wheelCenter(first));
        for (Pair pair : sheaves)
            centers.add(pair.center());
        centers.add(wheelCenter(last));

        for (int i = 1; i < centers.size(); i++) {
            Vector3d delta = new Vector3d(centers.get(i)).sub(centers.get(i - 1));
            if (delta.x * delta.x + delta.z * delta.z < 1e-6)
                return false;
        }

        Spans spans = spans(first, last, sheaves, radius);
        for (int i = 0; i < spans.left().size(); i++) {
            Vector3d direction = new Vector3d(centers.get(i + 1)).sub(centers.get(i));
            for (Span span : List.of(spans.left().get(i), spans.right().get(i))) {
                Vector3d delta = new Vector3d(span.end()).sub(span.start());
                if (!delta.isFinite() || delta.length() < .001 || delta.length() > 256 || delta.x * direction.x + delta.z * direction.z <= .001)
                    return false;
            }
        }
        return true;
    }

    public static boolean validWorldSpanGeometry(Level level, CableWheelBlockEntity first, CableWheelBlockEntity last,
                                                 List<Pair> sheaves, double radius) {
        if (SimulatedHelper.getContainingSubLevel(first) == null && SimulatedHelper.getContainingSubLevel(last) == null
            && sheaves.stream().allMatch(pair -> pair.subLevelId() == null))
            return validSpanGeometry(first.getBlockPos(), last.getBlockPos(), sheaves, radius);

        List<Vector3d> centers = new ArrayList<>();
        centers.add(worldPosition(first, wheelCenter(first.getBlockPos())));
        for (Pair pair : sheaves) {
            if (SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pair.row(true).getFirst(), TowerSheaveBlockEntity.class) == null
                || SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pair.row(false).getFirst(), TowerSheaveBlockEntity.class) == null)
                return false;
            centers.add(worldPairCenter(level, pair));
        }
        centers.add(worldPosition(last, wheelCenter(last.getBlockPos())));

        for (int i = 1; i < centers.size(); i++) {
            Vector3d delta = new Vector3d(centers.get(i)).sub(centers.get(i - 1));
            if (!delta.isFinite() || delta.lengthSquared() < 1e-6)
                return false;
        }

        Spans spans = worldSpans(level, first, last, sheaves, radius);
        for (int i = 0; i < spans.left().size(); i++) {
            Vector3d direction = new Vector3d(centers.get(i + 1)).sub(centers.get(i));
            for (Span span : List.of(spans.left().get(i), spans.right().get(i))) {
                Vector3d delta = new Vector3d(span.end()).sub(span.start());
                if (!delta.isFinite() || delta.length() < .001 || delta.length() > 256 || delta.dot(direction) <= .001)
                    return false;
            }
        }

        return true;
    }

    public static Spans spans(BlockPos first, BlockPos last, List<Pair> sheaves, double radius) {
        List<Vector3d> centers = new ArrayList<>();
        centers.add(wheelCenter(first));
        for (Pair pair : sheaves)
            centers.add(pair.center());

        centers.add(wheelCenter(last));
        List<Vector3d> directions = new ArrayList<>();
        for (int i = 1; i < centers.size(); i++) {
            Vector3d delta = new Vector3d(centers.get(i)).sub(centers.get(i - 1));
            directions.add(new Vector3d(delta.x, 0, delta.z).normalize());
        }

        Vector3d firstDirection = directions.getFirst();
        Vector3d lastDirection = directions.getLast();

        Vector3d firstSide = new Vector3d(-firstDirection.z, 0, firstDirection.x).mul(radius);
        Vector3d lastSide = new Vector3d(-lastDirection.z, 0, lastDirection.x).mul(radius);
        Vector3d leftStart = new Vector3d(centers.getFirst()).add(firstSide).fma(CableWheelBlockEntity.GUIDE_LENGTH, firstDirection);
        Vector3d rightStart = new Vector3d(centers.getFirst()).sub(firstSide).fma(CableWheelBlockEntity.GUIDE_LENGTH, firstDirection);

        List<Span> left = new ArrayList<>();
        List<Span> right = new ArrayList<>();
        for (int i = 0; i < sheaves.size(); i++) {
            Pair pair = sheaves.get(i);
            Vector3d incoming = directions.get(i);
            Vector3d outgoing = directions.get(i + 1);
            left.add(new Span(leftStart, pair.edge(true, incoming, true)));
            right.add(new Span(rightStart, pair.edge(false, incoming, true)));

            leftStart = pair.edge(true, outgoing, false);
            rightStart = pair.edge(false, outgoing, false);
        }

        Vector3d leftEnd = new Vector3d(centers.getLast()).add(lastSide).fma(-CableWheelBlockEntity.GUIDE_LENGTH, lastDirection);
        Vector3d rightEnd = new Vector3d(centers.getLast()).sub(lastSide).fma(-CableWheelBlockEntity.GUIDE_LENGTH, lastDirection);

        left.add(new Span(leftStart, leftEnd));
        right.add(new Span(rightStart, rightEnd));

        return new Spans(left, right);
    }

    public static Vector3d worldPosition(net.minecraft.world.level.block.entity.BlockEntity support, Vector3dc local) {
        Vec3 world = SimulatedHelper.toGlobalWorldPosition(support, new Vec3(local.x(), local.y(), local.z()));
        return new Vector3d(world.x, world.y, world.z);
    }

    public static Vector3d worldDirection(net.minecraft.world.level.block.entity.BlockEntity support, Vector3dc local) {
        Vec3 direction = SimulatedHelper.toContainingWorldDirection(support, new Vec3(local.x(), local.y(), local.z()));
        return new Vector3d(direction.x, direction.y, direction.z);
    }

    public static Vector3d worldPairCenter(Level level, Pair pair) {
        TowerSheaveBlockEntity sheave = SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pair.row(true).getFirst(), TowerSheaveBlockEntity.class);
        return sheave == null ? pair.center() : worldPosition(sheave, pair.center());
    }

    private static Vector3d worldPairEdge(Level level, Pair pair, boolean left, Vector3d direction, boolean entering) {
        TowerSheaveBlockEntity sheave = SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pair.row(left).getFirst(), TowerSheaveBlockEntity.class);
        if (sheave == null)
            return pair.edge(left, direction, entering);

        Vec3 local = SimulatedHelper.toContainingLocalDirection(sheave, new Vec3(direction.x, direction.y, direction.z));
        Vector3d alongRollers = new Vector3d(local.x, 0, local.z);
        if (alongRollers.lengthSquared() < 1e-8)
            return worldPosition(sheave, sheaveCenter(left ? pair.left() : pair.right()));

        return worldPosition(sheave, pair.edge(left, alongRollers.normalize(), entering));
    }

    public static Spans worldSpans(Level level, CableWheelBlockEntity first, CableWheelBlockEntity last, List<Pair> sheaves, double radius) {
        if (SimulatedHelper.getContainingSubLevel(first) == null && SimulatedHelper.getContainingSubLevel(last) == null
            && sheaves.stream().allMatch(pair -> pair.subLevelId() == null))
            return spans(first.getBlockPos(), last.getBlockPos(), sheaves, radius);

        return buildWorldSpans(level, first, worldPosition(last, wheelCenter(last.getBlockPos())),
            worldDirection(last, new Vector3d(0, 1, 0)), sheaves, radius);
    }

    public static Spans worldPartialSpans(Level level, CableWheelBlockEntity first, List<Pair> sheaves, double radius) {
        Vector3d end = worldPairCenter(level, sheaves.getLast());
        Vector3d previous = sheaves.size() == 1
            ? worldPosition(first, wheelCenter(first.getBlockPos())) : worldPairCenter(level, sheaves.get(sheaves.size() - 2));
        Vector3d forward = new Vector3d(end).sub(previous).normalize();
        return buildWorldSpans(level, first, new Vector3d(end).fma(8, forward), new Vector3d(0, 1, 0), sheaves, radius);
    }

    private static Spans buildWorldSpans(Level level, CableWheelBlockEntity first, Vector3d end,
                                         Vector3d endAxis, List<Pair> sheaves, double radius) {
        List<Vector3d> centers = new ArrayList<>();
        centers.add(worldPosition(first, wheelCenter(first.getBlockPos())));
        for (Pair pair : sheaves)
            centers.add(worldPairCenter(level, pair));
        centers.add(end);

        List<Vector3d> directions = new ArrayList<>();
        for (int i = 1; i < centers.size(); i++)
            directions.add(new Vector3d(centers.get(i)).sub(centers.get(i - 1)).normalize());

        Vector3d startAxis = worldDirection(first, new Vector3d(0, 1, 0));
        Vector3d firstDirection = new Vector3d(directions.getFirst()).fma(-directions.getFirst().dot(startAxis), startAxis).normalize();
        Vector3d lastDirection = new Vector3d(directions.getLast()).fma(-directions.getLast().dot(endAxis), endAxis).normalize();
        Vector3d firstSide = new Vector3d(firstDirection).cross(startAxis).normalize().mul(radius);
        Vector3d lastSide = new Vector3d(lastDirection).cross(endAxis).normalize().mul(radius);
        Vector3d leftStart = new Vector3d(centers.getFirst()).add(firstSide).fma(CableWheelBlockEntity.GUIDE_LENGTH, firstDirection);
        Vector3d rightStart = new Vector3d(centers.getFirst()).sub(firstSide).fma(CableWheelBlockEntity.GUIDE_LENGTH, firstDirection);

        List<Span> left = new ArrayList<>();
        List<Span> right = new ArrayList<>();
        for (int i = 0; i < sheaves.size(); i++) {
            Pair pair = sheaves.get(i);
            Vector3d incoming = directions.get(i), outgoing = directions.get(i + 1);
            left.add(new Span(leftStart, worldPairEdge(level, pair, true, incoming, true)));
            right.add(new Span(rightStart, worldPairEdge(level, pair, false, incoming, true)));
            leftStart = worldPairEdge(level, pair, true, outgoing, false);
            rightStart = worldPairEdge(level, pair, false, outgoing, false);
        }

        left.add(new Span(leftStart, new Vector3d(centers.getLast()).add(lastSide).fma(-CableWheelBlockEntity.GUIDE_LENGTH, lastDirection)));
        right.add(new Span(rightStart, new Vector3d(centers.getLast()).sub(lastSide).fma(-CableWheelBlockEntity.GUIDE_LENGTH, lastDirection)));
        return new Spans(left, right);
    }

    public static Vector3d wheelCenter(BlockPos pos) {
        return new Vector3d(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
    }

    public static Vector3d sheaveCenter(BlockPos pos) {
        return new Vector3d(pos.getX() + .5, pos.getY() + .75, pos.getZ() + .5);
    }
}
