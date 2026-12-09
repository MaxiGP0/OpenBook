package io.github.maxigp0.openbook.data.db

object Schema {
    const val VERSION = 1
    const val LATEST_MIGRATION_VERSION = 2

    const val TABLE_FOLDERS = "folders"
    const val TABLE_NOTEBOOKS = "notebooks"
    const val TABLE_ASSETS = "assets"
    const val TABLE_PAGES = "pages"
    const val TABLE_LAYERS = "layers"
    const val TABLE_ELEMENTS = "elements"
    const val TABLE_ASSET_REFS = "asset_refs"
    const val TABLE_DRAFTS = "draft_strokes"
    const val TABLE_CALIBRATION = "calibration"
    const val TABLE_CALIBRATION_SAMPLES = "calibration_samples"
    const val TABLE_SETTINGS = "settings"
    const val TABLE_META = "meta"

    val CREATE_STATEMENTS: List<String> = listOf(
        """
        CREATE TABLE folders (
          id TEXT PRIMARY KEY NOT NULL,
          name TEXT NOT NULL,
          color INTEGER NOT NULL,
          position INTEGER NOT NULL,
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL
        )
        """.trimIndent(),
        "CREATE UNIQUE INDEX idx_folders_position ON folders(position)",
        """
        CREATE TABLE notebooks (
          id TEXT PRIMARY KEY NOT NULL,
          folder_id TEXT REFERENCES folders(id) ON DELETE SET NULL,
          title TEXT NOT NULL,
          color INTEGER NOT NULL,
          cover TEXT,
          position INTEGER NOT NULL,
          default_template TEXT NOT NULL,
          page_width_mm REAL NOT NULL,
          page_height_mm REAL NOT NULL,
          page_dpi INTEGER NOT NULL DEFAULT 72,
          orientation TEXT NOT NULL DEFAULT 'portrait',
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL,
          deleted_at INTEGER
        )
        """.trimIndent(),
        "CREATE INDEX idx_notebooks_folder_position ON notebooks(folder_id, position)",
        """
        CREATE TABLE assets (
          hash TEXT PRIMARY KEY NOT NULL,
          mime TEXT NOT NULL,
          byte_size INTEGER NOT NULL,
          created_at INTEGER NOT NULL
        )
        """.trimIndent(),
        """
        CREATE TABLE pages (
          id TEXT PRIMARY KEY NOT NULL,
          notebook_id TEXT NOT NULL REFERENCES notebooks(id) ON DELETE CASCADE,
          position INTEGER NOT NULL,
          template TEXT NOT NULL,
          paper_color INTEGER NOT NULL,
          background_asset_id TEXT REFERENCES assets(hash) ON DELETE SET NULL,
          background_page_index INTEGER,
          background_crop TEXT,
          background_rotation INTEGER NOT NULL DEFAULT 0,
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL,
          deleted_at INTEGER
        )
        """.trimIndent(),
        "CREATE UNIQUE INDEX idx_pages_position_live ON pages(notebook_id, position) WHERE deleted_at IS NULL",
        """
        CREATE TABLE layers (
          id TEXT PRIMARY KEY NOT NULL,
          page_id TEXT NOT NULL REFERENCES pages(id) ON DELETE CASCADE,
          position INTEGER NOT NULL,
          name TEXT NOT NULL,
          visible INTEGER NOT NULL DEFAULT 1,
          opacity REAL NOT NULL DEFAULT 1.0,
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL,
          deleted_at INTEGER
        )
        """.trimIndent(),
        "CREATE UNIQUE INDEX idx_layers_position_live ON layers(page_id, position) WHERE deleted_at IS NULL",
        """
        CREATE TABLE elements (
          id TEXT PRIMARY KEY NOT NULL,
          page_id TEXT NOT NULL REFERENCES pages(id) ON DELETE CASCADE,
          layer_id TEXT NOT NULL REFERENCES layers(id) ON DELETE CASCADE,
          position INTEGER NOT NULL,
          type TEXT NOT NULL CHECK(type IN ('stroke','text','image','pdf_crop','shape')),
          style TEXT NOT NULL,
          transform TEXT NOT NULL,
          payload BLOB NOT NULL,
          payload_crc32 INTEGER NOT NULL,
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL,
          deleted_at INTEGER
        )
        """.trimIndent(),
        "CREATE UNIQUE INDEX idx_elements_position_live ON elements(page_id, layer_id, position) WHERE deleted_at IS NULL",
        "CREATE INDEX idx_elements_page ON elements(page_id)",
        "CREATE INDEX idx_elements_page_layer_position ON elements(page_id, layer_id, position)",
        """
        CREATE TABLE asset_refs (
          asset_hash TEXT NOT NULL REFERENCES assets(hash) ON DELETE CASCADE,
          owner_type TEXT NOT NULL,
          owner_id TEXT NOT NULL,
          PRIMARY KEY(asset_hash, owner_type, owner_id)
        )
        """.trimIndent(),
        "CREATE INDEX idx_asset_refs_owner ON asset_refs(owner_type, owner_id)",
        """
        CREATE TABLE draft_strokes (
          id TEXT PRIMARY KEY NOT NULL,
          page_id TEXT NOT NULL REFERENCES pages(id) ON DELETE CASCADE,
          layer_id TEXT NOT NULL REFERENCES layers(id) ON DELETE CASCADE,
          sequence INTEGER NOT NULL,
          position INTEGER NOT NULL,
          transform TEXT NOT NULL,
          points BLOB NOT NULL,
          style TEXT NOT NULL,
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL
        )
        """.trimIndent(),
        "CREATE UNIQUE INDEX idx_draft_strokes_page_sequence ON draft_strokes(page_id, layer_id, sequence)",
        """
        CREATE TABLE calibration (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          session_id TEXT NOT NULL,
          created_at INTEGER NOT NULL,
          device_model TEXT NOT NULL,
          pen_desc TEXT NOT NULL,
          sample_count INTEGER NOT NULL,
          class_stats TEXT NOT NULL,
          accept_threshold REAL NOT NULL,
          reject_threshold REAL NOT NULL,
          gap REAL NOT NULL,
          glove_mode INTEGER NOT NULL DEFAULT 0,
          app_build TEXT NOT NULL
        )
        """.trimIndent(),
        """
        CREATE TABLE calibration_samples (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          session_id TEXT NOT NULL,
          contact_class TEXT NOT NULL,
          size REAL NOT NULL,
          major REAL,
          minor REAL,
          protector INTEGER NOT NULL,
          timestamp INTEGER NOT NULL
        )
        """.trimIndent(),
        "CREATE INDEX idx_calibration_samples_session ON calibration_samples(session_id)",
        """
        CREATE TABLE settings (
          key TEXT PRIMARY KEY NOT NULL,
          value TEXT NOT NULL
        )
        """.trimIndent(),
        """
        CREATE TABLE meta (
          key TEXT PRIMARY KEY NOT NULL,
          value TEXT NOT NULL
        )
        """.trimIndent()
    )
}
