"""Exercise the production SQL with separate WAL reader and writer handles (no provider)."""
import sqlite3
from pathlib import Path
import re
import tempfile
import unittest

SOURCE = Path('app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/epg/GuideDb.kt')
DB = SOURCE.read_text(encoding='utf-8')
def query(key):
    return re.search(r'private const val ' + key + r' = """(.*?)"""', DB, re.S).group(1)
def statement(prefix):
    return re.search(r'"(' + prefix + r'[^"]+)"', DB).group(1)
SCHEMA = re.findall(r'db.execSQL\("(CREATE .*?)"\)', DB)
SUMMARY = query('SUMMARY')
PAGE = query('PAGE').replace('__IDS__', '?,?,?')
CHANNEL = statement('INSERT OR REPLACE INTO channels')
PROGRAMME = statement('INSERT OR REPLACE INTO programmes')
BIND = statement('INSERT OR REPLACE INTO bindings')
SNAPSHOT = statement('INSERT INTO snapshot')
PURGE = statement('DELETE FROM programmes WHERE')
CLEAR = re.findall(r'db.execSQL\("(DELETE FROM \w+)"\)', DB)
NOW = 1700000000

class TestGuideDb(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        path = Path(self.directory.name) / 'epg.sqlite'
        self.writer = sqlite3.connect(path, isolation_level=None, timeout=0.1)
        self.assertIn('setWriteAheadLoggingEnabled(true)', DB)
        self.assertIn('beginTransactionNonExclusive()', DB)
        self.assertEqual(self.writer.execute('PRAGMA journal_mode=WAL').fetchone()[0], 'wal')
        self.reader = sqlite3.connect(path, isolation_level=None, timeout=0.1)
        for stmt in SCHEMA: self.writer.execute(stmt)
        self.writer.execute('BEGIN IMMEDIATE')
        self.writer.execute(SNAPSHOT, ('alice', NOW, 'one', 9123, 1, 280))
        self.writer.executemany(CHANNEL, [('x','Uno'),('y','Dos'),('z','Tres')])
        self.writer.executemany(BIND, [(1, 'x', ''), (2, 'x', 'X'), (3, 'y', ''), (4, 'z', '')])
        self.writer.executemany(PROGRAMME, [
            ('x', NOW - 50, NOW + 1, 'current', 'description','category','episode'),
            ('x', NOW + 1, NOW + 3600, 'next', '', '', ''),
            ('y', NOW - 3600, NOW, 'finished', '', '', ''),
            ('y', NOW + 43200, NOW + 43320, 'outside', '', '', ''),
            ('z', NOW - 4*86400, NOW - 3*86400, 'ancient', '', '', ''),
        ])
        self.writer.execute('COMMIT')
    def test_old_only_document_does_not_displace_working_xmltv(self):
        useful = query("USABLE")
        args = (NOW+43200,NOW)
        self.assertTrue(self.writer.execute(useful,args).fetchone())
        self.writer.execute("BEGIN IMMEDIATE")
        self.writer.execute("DELETE FROM programmes")
        self.writer.execute(PROGRAMME, ("x",NOW-400,NOW-1,"old","", "", ""))
        self.assertIsNone(self.writer.execute(useful,args).fetchone())
        self.assertTrue(self.reader.execute(useful,args).fetchone())
        self.writer.execute("ROLLBACK")
        self.assertTrue(self.writer.execute(useful,args).fetchone())

    def tearDown(self):
        self.reader.close()
        self.writer.close()
        self.directory.cleanup()
    def page(self, owner='alice'):
        return self.reader.execute(PAGE, ('1', '2', '3', str(NOW + 43200), str(NOW), owner)).fetchall()
    def summary(self, owner='alice'):
        return self.reader.execute(SUMMARY, (str(NOW + 43200), str(NOW), owner)).fetchone()
    def test_half_open_and_stream_coverage(self):
        self.assertEqual(self.summary(), (NOW, 9123, 1, 280, 3, 5, 4, 2))
        self.assertEqual([(row[0],row[4]) for row in self.page()],
            [(1,'current'),(1,'next'),(2,'current'),(2,'next')])
    def test_whole_cache_disabled_for_other_accounts(self):
        self.assertEqual(self.page('bob'), [])
        self.assertIsNone(self.summary('bob'))
    def test_wal_preserves_old_after_interrupted_stream(self):
        before = self.page()
        self.writer.execute('BEGIN IMMEDIATE')
        for stmt in CLEAR: self.writer.execute(stmt)
        self.writer.execute(CHANNEL, ('new', 'Nueva'))
        self.assertEqual(self.page(), before)
        self.writer.execute('ROLLBACK')
        self.assertEqual(self.page(), before)
    def test_swap_account_and_expire(self):
        self.writer.execute('BEGIN IMMEDIATE')
        for stmt in CLEAR: self.writer.execute(stmt)
        self.writer.execute(CHANNEL, ('new','Nueva'))
        self.writer.execute(BIND,(1,'new',''))
        self.writer.execute(PROGRAMME, ('new',NOW,NOW+60,'second','', '', ''))
        self.writer.execute(SNAPSHOT, ('bob', NOW, 'two', 120, 0, 34))
        self.assertIsNone(self.summary('bob'))
        self.writer.execute('COMMIT')
        self.assertEqual(self.page('alice'), [])
        self.assertEqual(self.page('bob')[0][4], 'second')
        self.assertEqual(self.summary('bob'), (NOW, 120, 0, 34, 1, 1, 1, 1))
    def test_three_days_purge_and_pattern_preservation(self):
        self.writer.execute(PURGE,(NOW - 3*86400,))
        self.assertEqual(self.summary()[5], 4)
        self.assertEqual(self.summary()[-1], 2)
    def test_index_and_compiled_bindings(self):
        plans = [row[-1] for row in self.reader.execute('EXPLAIN QUERY PLAN ' + PAGE, (1,2,3,NOW+43200,NOW,'alice'))]
        self.assertTrue(any('channel_start' in text for text in plans), plans)
        self.assertEqual(self.writer.execute('PRAGMA integrity_check').fetchone(), ('ok',))
    def test_duplicate_does_not_double_count(self):
        self.writer.execute(PROGRAMME, ('x', NOW - 50, NOW+1, 'correction','','',''))
        self.assertEqual(self.summary()[5], 5)
        self.assertEqual(self.page()[0][4], 'correction')
    def test_28000_unique_streams_and_strict_12h_boundary(self):
        self.writer.execute('BEGIN IMMEDIATE')
        self.writer.executemany(BIND, ((i,'x' if i <= 22400 else 'y','') for i in range(1,28001)))
        self.writer.execute('COMMIT')
        self.assertEqual(self.summary()[-2:], (28000,22400))
        self.assertEqual(self.reader.execute('SELECT COUNT(*) FROM bindings').fetchone(), (28000,))

if __name__ == '__main__':
    unittest.main(verbosity=2)
