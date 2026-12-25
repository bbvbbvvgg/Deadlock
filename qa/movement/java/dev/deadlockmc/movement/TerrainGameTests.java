package dev.deadlockmc.movement;
import dev.deadlockmc.api.*;
import dev.deadlockmc.movement.physics.*;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;

/** Real Minecraft collision/shapes/raycast; mock server player, not a local graphical client. */
public final class TerrainGameTests implements FabricGameTest {
    private static void ok(boolean b,String why){if(!b)throw new AssertionError(why);}
    @GameTest(templateName=FabricGameTest.EMPTY_STRUCTURE,tickLimit=200)
    public void traversalTerrain(TestContext c){
        var world=c.getWorld();var p=c.createMockCreativeServerPlayerInWorld();var base=c.getAbsolutePos(new BlockPos(2,2,2));
        ok(Services.find(MovementService.class).isPresent()&&Services.find(RailService.class).isPresent(),"production movement hooks not registered");
        p.refreshPositionAndAngles(base.getX()+.5,base.getY(),base.getZ()+.49,0,0);
        world.setBlockState(base.down(),Blocks.STONE.getDefaultState());
        var jump=new MoveInput(MoveInput.JUMP|MoveInput.GRAB,1,0);var ledge=new TerrainTraversal();
        ok(ledge.visit(p,jump,false)==null,"no phantom ledge on open floor");
        world.setBlockState(base.south(),Blocks.STONE.getDefaultState());
        var v=ledge.visit(p,jump,false);
        ok(v!=null&&v.impulse().y()>.14&&v.action()==MovementState.Action.MANTLE,"clear one-block ledge did not trigger mantle");
        ledge.reset();
        world.setBlockState(base.up(2),Blocks.STONE.getDefaultState());
        ok(ledge.visit(p,jump,false)==null,"low ceiling must reject mantle");
        world.setBlockState(base.up(2),Blocks.AIR.getDefaultState());
        // A wall that lies between start and end must block cable movement, even with clear space at the endpoint.
        ok(!MovementModule.clearSweep(world,p,new V3(0,0,2.4)),"sweep ignored intervening wall");
        world.setBlockState(base.south(),Blocks.AIR.getDefaultState());
        ok(MovementModule.clearSweep(world,p,new V3(0,0,2.4)),"clear cable route incorrectly blocked");
        p.refreshPositionAndAngles(base.getX()+.02,base.getY(),base.getZ()+.5,0,0);
        world.setBlockState(base.up(),Blocks.CHAIN.getDefaultState());
        var rope=new TerrainTraversal();var grab=rope.visit(p,jump,false);
        ok(grab!=null&&grab.action()==MovementState.Action.ROPE&&grab.impulse().y()>0,"vertical chain not climbable");
        var descending=new MoveInput(MoveInput.JUMP|MoveInput.CROUCH,0,0);
        var atFloor=rope.visit(p,descending,false);
        ok(atFloor!=null&&atFloor.impulse().y()==0,"chain must not descend through a solid floor");
        p.refreshPositionAndAngles(base.getX()+.02,base.getY()+.45,base.getZ()+.5,0,0);
        var down=rope.visit(p,descending,false);
        ok(down!=null&&down.impulse().y()<0,"chain descent while hanging above floor");
        ok(rope.visit(p,jump,true)==null,"stun must drop grip");
        world.setBlockState(base.up(),Blocks.AIR.getDefaultState());
        c.complete();
    }
}
