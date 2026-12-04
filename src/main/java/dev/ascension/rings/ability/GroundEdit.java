package dev.ascension.rings.ability;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * บันทึกบล็อกเดิมก่อนสกิลแก้ภูมิประเทศ (ขุดหลุม/หลุมกระแทก) เพื่อ "คืนสภาพ" ตอนจบสกิล
 * คืนเฉพาะบล็อกที่ยังเป็นของที่สกิลวางไว้ (ผู้เล่นวางอย่างอื่นทับไว้ = ไม่ทับของผู้เล่น) และคืนจากล่างขึ้นบน
 * ใช้ซ้ำกับกระบี่เล่มอื่นที่แก้พื้นได้
 */
final class GroundEdit {
    private static final int FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;

    private final Map<BlockPos, BlockState> orig = new LinkedHashMap<>();
    private final Map<BlockPos, Block> placed = new HashMap<>();
    private List<BlockPos> queue = null;
    private int qi = 0;

    int size() {
        return orig.size();
    }

    /** เปลี่ยนบล็อกที่ pos เป็น ns (จำของเดิมไว้) — ข้าม bedrock, บล็อกที่มี block entity (หีบ ฯลฯ), chunk ที่ยังไม่โหลด */
    boolean set(ServerWorld w, BlockPos pos, BlockState ns) {
        if (!w.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) return false;
        if (pos.getY() <= w.getBottomY() + 1 || pos.getY() >= w.getTopY() - 1) return false;
        BlockState cur = w.getBlockState(pos);
        if (cur.getBlock() == ns.getBlock()) return false;
        if (!cur.isAir() && cur.getHardness(w, pos) < 0) return false;
        if (cur.hasBlockEntity()) return false;
        BlockPos ip = pos.toImmutable();
        orig.putIfAbsent(ip, cur);
        placed.put(ip, ns.getBlock());
        w.setBlockState(ip, ns, FLAGS);
        queue = null;
        return true;
    }

    /** คืนบล็อกเดิมไม่เกิน max รายการ (จากล่างขึ้นบน) แล้วคืนจำนวนที่ยังเหลือ */
    int restore(ServerWorld w, int max) {
        if (orig.isEmpty()) return 0;
        if (queue == null) {
            queue = new ArrayList<>(orig.keySet());
            queue.sort(Comparator.comparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ));
            qi = 0;
        }
        int done = 0;
        while (qi < queue.size() && done < max) {
            BlockPos p = queue.get(qi++);
            if (!w.isChunkLoaded(p.getX() >> 4, p.getZ() >> 4)) continue;
            BlockState cur = w.getBlockState(p);
            Block mine = placed.get(p);
            if (mine != null && cur.getBlock() == mine) {
                w.setBlockState(p, orig.get(p), FLAGS);
            }
            done++;
        }
        int rem = queue.size() - qi;
        if (rem <= 0) {
            orig.clear();
            placed.clear();
            queue = null;
            qi = 0;
            return 0;
        }
        return rem;
    }

    void restoreAll(ServerWorld w) {
        while (restore(w, 4096) > 0) {
            // restore() ขยับตัวชี้ไปข้างหน้าเสมอ จึงจบเองแม้บาง chunk ไม่โหลด
        }
    }

    /** ทิ้งบันทึก (ถาวร) */
    void forget() {
        orig.clear();
        placed.clear();
        queue = null;
        qi = 0;
    }
}
