package dev.deadlockmc.platform;

import net.minecraft.nbt.*;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

final class SavedMatchTest {
    @Test void offlineStashAndRoundSurviveBinaryNbt() throws Exception {
        UUID id=new UUID(6,42);SavedMatch a=new SavedMatch();
        assertTrue(a.game.join(id,1,"kelvin",false));assertTrue(a.game.start());assertTrue(a.game.credit(id,3200));a.game.advance();
        a.spentPoints.put(id,2);a.returns.put(id,new SavedMatch.Destination("minecraft:the_nether",12.125,79.5,-180.75,35.5f,-17f));
        a.rejuvenations.put(id,new SavedMatch.Destination("deadlockmc:cursed_apple",24.2,81,1.3,-17,0));
        NbtCompound backup=new NbtCompound(),stack=new NbtCompound();stack.putString("id","minecraft:diamond");stack.putByte("Count",(byte)1);stack.putByte("Slot",(byte)5);
        NbtCompound tag=new NbtCompound(),display=new NbtCompound();display.putString("Name",net.minecraft.text.Text.Serializer.toJson(net.minecraft.text.Text.literal("test keepsake")));tag.put("display",display);stack.put("tag",tag);
        NbtList inventory=new NbtList();inventory.add(stack);backup.put("items",inventory);backup.putString("mode","creative");backup.putFloat("bar",.47f);
        a.stashes.put(id,backup);
        java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
        try(java.io.DataOutputStream out=new java.io.DataOutputStream(bytes)){NbtIo.write(a.writeNbt(new NbtCompound()),out);}
        NbtCompound parsed;
        try(java.io.DataInputStream in=new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))){parsed=NbtIo.read(in);}
        SavedMatch b=SavedMatch.read(parsed);
        assertEquals(a.game.snapshot(),b.game.snapshot());assertEquals(a.spentPoints,b.spentPoints);assertEquals(a.returns,b.returns);assertEquals(a.rejuvenations,b.rejuvenations);
        assertEquals(a.stashes,b.stashes);assertNotSame(a.stashes.get(id),b.stashes.get(id));
        assertEquals(stack.getCompound("tag"),b.stashes.get(id).getList("items",NbtElement.COMPOUND_TYPE).getCompound(0).getCompound("tag"));
        b.game.reset();assertEquals("minecraft:diamond",b.stashes.get(id).getList("items",NbtElement.COMPOUND_TYPE).getCompound(0).getString("id"));
    }
    @Test void differentSavesDoNotShareRoundOrStash() {
        var a=new SavedMatch();var b=new SavedMatch();UUID id=UUID.randomUUID();
        a.game.join(id,0,"abrams",false);a.game.start();a.stashes.put(id,new NbtCompound());
        assertFalse(b.game.playing());assertNull(b.game.member(id));assertTrue(b.stashes.isEmpty());
    }
}
