package to.etc.dbutil.reverse;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import to.etc.dbutil.schema.ColumnType;
import to.etc.dbutil.schema.DbColumn;
import to.etc.dbutil.schema.DbRelation;
import to.etc.dbutil.schema.DbSchema;
import to.etc.dbutil.schema.DbTable;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tests how the Oracle reverser handles foreign keys whose parent is in another schema, or is not
 * accessible. The Oracle dictionary is faked: the test only defines what ALL_CONSTRAINTS and
 * ALL_CONS_COLUMNS return.
 */
final public class OracleReverserRelationTest {
	/** The rows of ALL_CONSTRAINTS for the child table: name, owner, table, r_owner, r_constraint_name, delete_rule */
	private final List<List<String>> m_constraintList = new ArrayList<>();

	/** The rows of ALL_CONS_COLUMNS by owner.constraint: column_name, table_name */
	private final Map<String, List<List<String>>> m_columnMap = new HashMap<>();

	private final Map<String, DbSchema> m_schemaMap = new HashMap<>();

	private final Connection m_connection = createConnection();

	private OracleReverser m_reverser;

	private DbTable m_child;

	@Before
	public void setUp() {
		m_reverser = new OracleReverser(null, Set.of()) {
			@Override
			public DbSchema findSchema(String name) {
				return m_schemaMap.get(name);
			}
		};
		m_child = createTable("APP", "CHILD", "A_ID", "B_ID");
	}

	@Test
	public void inaccessibleParentIsSkippedAndOthersAreKept() throws Exception {
		DbTable parent = createTable("APP", "PARENT", "ID");
		addForeignKey("FK_HIDDEN", "A_ID", "OTHER", "PK_HIDDEN");
		createTable("OTHER", "SOMETHING", "ID");
		addForeignKey("FK_OK", "B_ID", "APP", "PK_PARENT");
		m_columnMap.put("APP.PK_PARENT", List.of(List.of("ID", "PARENT")));

		m_reverser.reverseChildRelations(m_connection, m_child);

		DbRelation relation = getOnlyRelation();
		Assert.assertEquals("FK_OK", relation.getName());
		Assert.assertSame(parent, relation.getParent());
	}

	@Test
	public void parentIsTakenFromItsOwnSchema() throws Exception {
		createTable("APP", "PARENT", "ID");
		DbTable otherParent = createTable("OTHER", "PARENT", "ID");
		addForeignKey("FK_OTHER", "A_ID", "OTHER", "PK_PARENT");
		m_columnMap.put("OTHER.PK_PARENT", List.of(List.of("ID", "PARENT")));

		m_reverser.reverseChildRelations(m_connection, m_child);

		Assert.assertSame(otherParent, getOnlyRelation().getParent());
	}

	@Test
	public void parentInSchemaThatIsNotReversedIsSkipped() throws Exception {
		addForeignKey("FK_OTHER", "A_ID", "OTHER", "PK_PARENT");
		m_columnMap.put("OTHER.PK_PARENT", List.of(List.of("ID", "PARENT")));

		m_reverser.reverseChildRelations(m_connection, m_child);

		Assert.assertTrue(m_child.internalGetChildRelationList().isEmpty());
	}

	@Test
	public void realColumnCountMismatchStillFails() {
		createTable("APP", "PARENT", "ID", "ID2");
		addForeignKey("FK_BAD", "A_ID", "APP", "PK_PARENT");
		m_columnMap.put("APP.PK_PARENT", List.of(List.of("ID", "PARENT"), List.of("ID2", "PARENT")));

		Assert.assertThrows(IllegalStateException.class, () -> m_reverser.reverseChildRelations(m_connection, m_child));
	}

	@NonNull
	private DbRelation getOnlyRelation() {
		List<DbRelation> list = m_child.internalGetChildRelationList();
		Assert.assertEquals(1, list.size());
		return list.get(0);
	}

	private void addForeignKey(String name, String column, String parentOwner, String parentConstraint) {
		m_constraintList.add(List.of(name, "APP", "CHILD", parentOwner, parentConstraint, "NO ACTION"));
		m_columnMap.put("APP." + name, List.of(List.of(column, "CHILD")));
	}

	@NonNull
	private DbTable createTable(String schemaName, String tableName, String... columnNames) {
		DbSchema schema = m_schemaMap.computeIfAbsent(schemaName, name -> new DbSchema(m_reverser, name, null));
		DbTable table = schema.createTable(tableName);
		List<DbColumn> columnList = new ArrayList<>();
		Map<String, DbColumn> columnMap = new HashMap<>();
		for(String columnName : columnNames) {
			DbColumn column = new DbColumn(table, columnName, ColumnType.NUMBER, -1, 10, 0, false, Boolean.FALSE);
			column.setSqlType(Types.NUMERIC);
			columnList.add(column);
			columnMap.put(columnName, column);
		}
		table.initializeColumns(columnList, columnMap);
		return table;
	}

	@NonNull
	private Connection createConnection() {
		return proxy(Connection.class, (method, args) -> "prepareStatement".equals(method) ? createStatement((String) args[0]) : null);
	}

	@NonNull
	private PreparedStatement createStatement(String sql) {
		Map<Object, Object> parameterMap = new HashMap<>();
		return proxy(PreparedStatement.class, (method, args) -> {
			switch(method) {
				default:
					return null;
				case "setString":
					return parameterMap.put(args[0], args[1]);
				case "executeQuery":
					if(sql.contains("all_cons_columns"))
						return createResultSet(m_columnMap.getOrDefault(parameterMap.get(1) + "." + parameterMap.get(2), List.of()));
					return createResultSet(m_constraintList);
			}
		});
	}

	@NonNull
	private static ResultSet createResultSet(List<List<String>> rowList) {
		int[] current = {-1};
		return proxy(ResultSet.class, (method, args) -> {
			switch(method) {
				default:
					return null;
				case "next":
					return ++current[0] < rowList.size();
				case "getString":
					return rowList.get(current[0]).get((Integer) args[0] - 1);
			}
		});
	}

	@NonNull
	private static <T> T proxy(Class<T> type, FakeCall call) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (self, method, args) -> call.invoke(method.getName(), args)));
	}

	@FunctionalInterface
	private interface FakeCall {
		Object invoke(String method, Object[] args) throws Exception;
	}
}
