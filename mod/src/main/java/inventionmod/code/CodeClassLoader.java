package inventionmod.code;

import java.util.HashMap;
import java.util.Map;

/** Holds the classes of one revision of one invention, each with the time limit built in. */
class CodeClassLoader extends ClassLoader {
	private final Map<String, byte[]> classFiles = new HashMap<>();

	CodeClassLoader(Map<String, byte[]> classFiles) {
		super(CodeClassLoader.class.getClassLoader());
		this.classFiles.putAll(classFiles);
	}

	@Override
	protected Class<?> findClass(String name) throws ClassNotFoundException {
		byte[] classFile = classFiles.get(name.replace('.', '/'));
		if (classFile == null) {
			throw new ClassNotFoundException(name);
		}
		byte[] checkedFile = CodeGuard.addChecks(classFile);
		return defineClass(name, checkedFile, 0, checkedFile.length);
	}
}
