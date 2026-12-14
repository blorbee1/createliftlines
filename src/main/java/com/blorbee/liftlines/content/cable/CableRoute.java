package com.blorbee.liftlines.content.cable;

import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.config.ServerConfig;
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

    public record Pair(BlockPos left, BlockPos right, int leftNegative, int leftPositive, int rightNegative, int rightPositive, List<BlockPos> missing) {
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
            return new Pair(left, right, leftNegative, leftPositive, rightNegative, rightPositive, List.copyOf(removed));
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

    private static int rowExtent(Level level, BlockPos anchor, Direction direction, @Nullable java.util.UUID owner) {
        int count = 0;
        for (int i = 1; i <= MAX_ROW_EXTENSION; i++) {
            BlockPos pos = anchor.relative(direction, i);
            if (!level.isLoaded(pos) || !(level.getBlockState(pos).getBlock() instanceof TowerSheaveBlock))
                break;
            if (owner != null && (!(level.getBlockEntity(pos) instanceof TowerSheaveBlockEntity sheave) || !sheave.isAvailable() && !sheave.belongsTo(owner)))
                break;
            count = i;
        }
        return count;
    }

    public static Pair discoverRows(Level level, Pair pair, @Nullable java.util.UUID owner) {
        Direction dir = pair.rowDirection();
        List<BlockPos> missing = new ArrayList<>(pair.missing());

        missing.removeIf(pos -> level.isLoaded(pos) && level.getBlockEntity(pos) instanceof TowerSheaveBlockEntity sheave
            && (owner == null || sheave.isAvailable() || sheave.belongsTo(owner)));

        Pair restored = new Pair(pair.left(), pair.right(), pair.leftNegative(), pair.leftPositive(),
            pair.rightNegative(), pair.rightPositive(), List.copyOf(missing));

        List<BlockPos> left = restored.row(true);
        List<BlockPos> right = restored.row(false);
        if (left.isEmpty() || right.isEmpty())
            return restored;

        int ln = pair.leftNegative() + rowExtent(level, pair.left().relative(dir, -pair.leftNegative()), dir.getOpposite(), owner);
        int lp = pair.leftPositive() + rowExtent(level, pair.left().relative(dir, pair.leftPositive()), dir, owner);
        int rn = pair.rightNegative() + rowExtent(level, pair.right().relative(dir, -pair.rightNegative()), dir.getOpposite(), owner);
        int rp = pair.rightPositive() + rowExtent(level, pair.right().relative(dir, pair.rightPositive()), dir, owner);

        return new Pair(pair.left(), pair.right(), Math.min(128, ln), Math.min(128, lp), Math.min(128, rn), Math.min(128, rp), List.copyOf(missing));
    }

    private static List<Pair> matchingPairs(Level level, BlockPos selected, Vector3d incoming, int spacing) {
        List<Pair> candidates = new ArrayList<>();
        if (!level.isLoaded(selected) || !(level.getBlockState(selected).getBlock() instanceof TowerSheaveBlock) || incoming.x * incoming.x + incoming.z * incoming.z < 1e-8)
            return candidates;

        Vector3d horizontal = new Vector3d(incoming.x, 0, incoming.z).normalize();
        Vector3d side = new Vector3d(-horizontal.z, 0, horizontal.x);
        for (Direction across : Direction.Plane.HORIZONTAL) {
            Direction row = across.getClockWise();
            int negative = rowExtent(level, selected, row.getOpposite(), null);
            int positive = rowExtent(level, selected, row, null);

            BlockPos anchor = null;
            for (int offset = -negative; offset <= positive; offset++) {
                BlockPos candidate = selected.relative(row, offset);
                BlockPos partner = candidate.relative(across, spacing);
                if (level.isLoaded(partner) && level.getBlockState(partner).getBlock() instanceof TowerSheaveBlock) {
                    if (anchor == null || Math.abs(offset) < Math.abs((anchor.getX() - selected.getX()) + (anchor.getZ() - selected.getZ())))
                        anchor = candidate;
                }
            }

            if (anchor == null)
                continue;

            BlockPos partner = anchor.relative(across, spacing);
            Vector3d delta = new Vector3d(partner.getX() - anchor.getX(), 0, partner.getZ() - anchor.getZ());

            Pair pair = delta.dot(side) > 0 ? new Pair(partner.immutable(), anchor.immutable()) : new Pair(anchor.immutable(), partner.immutable());
            Pair discovered = discoverRows(level, pair, null);

            Vector3d previous = new Vector3d(selected.getX() + .5, selected.getY() + 1.0, selected.getZ() + .5).sub(incoming);
            Vector3d routeDirection = discovered.center().sub(previous);
            if (routeDirection.x * routeDirection.x + routeDirection.z * routeDirection.z > 1e-8 && aligned(discovered, routeDirection))
                candidates.add(discovered);
        }

        return candidates;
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
        SPAN_UNLOADED("liftlines.cable.error.span_unloaded"),
        SPAN_OBSTRUCTED("liftlines.cable.error.span_obstructed");

        public final String key;
        Failure(String key) { this.key = key; }
    }

    public static Component errorMessage(String key, CableStrength strength) {
        return switch (key) {
            case "liftlines.cable.error.too_many_sheaves" -> Component.translatable(key, ServerConfig.MAX_SHEAVE_PAIRS.get());
            case "liftlines.cable.error.span_too_long" -> Component.translatable(key, strength.maxSpan());
            case "liftlines.cable.error.span_too_short" -> Component.translatable(key, ServerConfig.MIN_CABLE_SPAN.get());
            case "liftlines.cable.error.turn_too_sharp" -> Component.translatable(key, ServerConfig.MAX_CABLE_TURN.get());
            case "liftlines.cable.error.span_too_steep" -> Component.translatable(key, ServerConfig.MAX_CABLE_INCLINE.get());
            case "liftlines.cable.error.sheaves_misaligned" -> Component.translatable(key, ServerConfig.MAX_SHEAVE_ALIGNMENT.get());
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
        if (Sable.HELPER.getContaining(level, first) != null || last != null && Sable.HELPER.getContaining(level, last) != null)
            return Validation.fail(Failure.SUBLEVEL_UNSUPPORTED);

        for (BlockPos selected : selections)
            if (Sable.HELPER.getContaining(level, selected) != null)
                return Validation.fail(Failure.SUBLEVEL_UNSUPPORTED);

        if (selections.size() > ServerConfig.MAX_SHEAVE_PAIRS.get())
            return Validation.fail(Failure.TOO_MANY_SHEAVES);

        List<Pair> result = new ArrayList<>();
        Set<BlockPos> used = new HashSet<>();
        Vector3d previous = wheelCenter(first);
        Vector3d priorDirection = null;
        for (BlockPos selected : selections) {
            int spacing = (int) Math.round(radius(level, first) * 2);
            Vector3d guess = new Vector3d(selected.getX() + .5, selected.getY() + 1.0, selected.getZ() + .5).sub(previous);
            Failure pairing = pairFailure(level, selected, spacing, guess);
            if (pairing != null)
                return Validation.fail(pairing);

            Pair pair = findPair(level, selected, guess, spacing);

            if (pair == null)
                return Validation.fail(Failure.SPAN_TOO_SHORT);

            for (BlockPos pos : pair.row(true)) {
                if (!used.add(pos))
                    return Validation.fail(Failure.SHEAVE_REPEATED);
                if (sheaveInUse(level, pos))
                    return Validation.fail(Failure.SHEAVE_IN_USE);
            }

            for (BlockPos pos : pair.row(false)) {
                if (!used.add(pos))
                    return Validation.fail(Failure.SHEAVE_REPEATED);
                if (sheaveInUse(level, pos))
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

            if (last != null && !validSpanGeometry(first, last, result, radius(level, first)))
                return Validation.fail(Failure.SPAN_TOO_SHORT);

            Spans spans = spans(first, end, result, radius(level, first));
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

    @Nullable
    private static Failure pairFailure(Level level, BlockPos selected, int spacing, Vector3d incoming) {
        if (!level.isLoaded(selected) || !(level.getBlockState(selected).getBlock() instanceof TowerSheaveBlock))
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

            if (!level.isLoaded(pos))
                return Failure.SPAN_UNLOADED;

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

    public static Vector3d wheelCenter(BlockPos pos) {
        return new Vector3d(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
    }

    public static Vector3d sheaveCenter(BlockPos pos) {
        return new Vector3d(pos.getX() + .5, pos.getY() + 1.0, pos.getZ() + .5);
    }
}
