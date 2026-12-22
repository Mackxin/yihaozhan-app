package xyz.yihaozhan.app.reader.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction

/**
 * App 3.0：本地「私人数据」统一表（`space_items`）。
 *
 * 字段跟 Web 端 v227 的 IndexedDB `space` 仓库同一套规范：
 * `id / type / title / content / tags / createdAt / updatedAt / deletedAt / version` + 预留 `extra`（JSON：置顶、待办完成态、图片路径等）。
 * 随记 / 收集箱 / 摘录 / 随手记 / 待办都镜像进这一张表，供统一搜索、自动备份和以后的同步使用。
 *
 * ⚠️ 建表 SQL（AppDatabase.MIGRATION_6_7）的列顺序、类型、NOT NULL 必须和这里的声明逐字对上，
 * 否则 Room 运行期 schema 校验会抛 `Migration didn't properly handle: space_items`。
 * 这里没有任何 `@ColumnInfo(defaultValue = ...)`，所以迁移 SQL 里也**不写 DEFAULT**。
 */
@Entity(tableName = "space_items")
data class SpaceRow(
    @PrimaryKey val id: String,
    val type: String,
    val title: String,
    val content: String,
    val tags: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long,
    val version: Int,
    val extra: String
)

@Dao
abstract class SpaceDao {

    @Query("SELECT * FROM space_items ORDER BY updatedAt DESC")
    abstract fun all(): List<SpaceRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun insertAll(rows: List<SpaceRow>)

    @Query("DELETE FROM space_items")
    abstract fun clear()

    /** 整表替换：老仓库才是唯一真源，这里每次全量镜像，不做增量 diff */
    @Transaction
    open fun replaceAll(rows: List<SpaceRow>) {
        clear()
        insertAll(rows)
    }
}
