package com.secretary.planner;

import androidx.annotation.NonNull;
import androidx.room.*;
import java.util.List;
import java.util.Arrays;
import java.io.ByteArrayOutputStream;

@Database(entities={PlannerDatabase.Part.class}, version=1, exportSchema=false)
public abstract class PlannerDatabase extends RoomDatabase {
    // Bound cursor rows even when the planner contains years of history.
    @Entity(tableName="planner_parts")
    public static class Part {
        @PrimaryKey public int position;
        @NonNull public byte[] bytes = new byte[0];
    }
    @Dao public interface Parts {
        @Query("SELECT * FROM planner_parts ORDER BY position") List<Part> read();
        @Query("DELETE FROM planner_parts") void clear();
        @Insert void add(Part part);
    }
    public abstract Parts parts();

    public byte[] readSnapshot() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int index = 0;
        for (Part part : parts().read()) {
            if (part.position != index++) throw new IllegalStateException("Incomplete planner");
            out.write(part.bytes, 0, part.bytes.length);
        }
        return out.toByteArray();
    }
    public void replaceSnapshot(byte[] data) {
        runInTransaction(() -> {
            parts().clear();
            int size = 256 * 1024;
            for (int start=0; start<data.length; start+=size) {
                Part part = new Part();
                part.position = start/size;
                part.bytes = Arrays.copyOfRange(data,start,Math.min(start+size,data.length));
                parts().add(part);
            }
            if (!Arrays.equals(data,readSnapshot())) throw new IllegalStateException("Planner verification failed");
        });
    }
}
